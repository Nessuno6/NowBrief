package com.kakao.taxi.data.repository

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.resume

private const val TAG = "HCRepo"

/**
 * Native Health Connect repository — zero Samsung Health dependency.
 *
 * ═══════════════════════════════════════════════════════════════
 *  SLEEP LOGIC  (YESTERDAY / TODAY-NAP phases)
 * ═══════════════════════════════════════════════════════════════
 *
 * PHASE A — YESTERDAY_NIGHT  (no nap detected yet today)
 *   Window : yesterday noon → today 06:00 AM
 *   Filter : only sessions starting at/after yesterday 18:00 or before today 06:00
 *   Display: combined night total + stage breakdown
 *   Goal   : user's NIGHT goal (default 7.5h)
 *
 * PHASE B — TODAY_NAP  (user has slept past today noon)
 *   Window : today 06:00 AM → now
 *   Trigger: any session ending after today noon with actualMinutes ≥ 30
 *   Display: combined nap total
 *   Goal   : user's NAP goal (default 1.5h)
 *
 * ═══════════════════════════════════════════════════════════════
 *  HC FORCE-DATA STRATEGY
 * ═══════════════════════════════════════════════════════════════
 *  • freshClient() — new HealthConnectClient.getOrCreate() every call (no stale cache)
 *  • 2-ring fetch — retry once with 300ms gap on any exception
 *  • snapshot() runs ALL reads in parallel (coroutineScope + async)
 *  • Per-read 8s timeout — no single read can block the whole snapshot
 *  • Partial data returned even if some reads fail (null/-1 for that field)
 * ═══════════════════════════════════════════════════════════════
 */
class HealthConnectRepository(private val context: Context) {

    // ── Availability ──────────────────────────────────────────────────────────

    val sdkStatus: Int by lazy { HealthConnectClient.getSdkStatus(context) }
    val isAvailable: Boolean get() = sdkStatus == HealthConnectClient.SDK_AVAILABLE
    val needsUpdate: Boolean
        get() = sdkStatus == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED

    /** Fresh client every call — stale cached clients silently return empty lists. */
    private fun freshClient(): HealthConnectClient? =
        if (isAvailable) try {
            HealthConnectClient.getOrCreate(context)
        } catch (e: Exception) {
            Log.e(TAG, "freshClient: ${e.message}"); null
        } else null

    val requiredPermissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
    )

    suspend fun getGrantedPermissions(): Set<String> = withContext(Dispatchers.IO) {
        val c = freshClient() ?: return@withContext emptySet()
        try { c.permissionController.getGrantedPermissions() }
        catch (e: Exception) { Log.w(TAG, "getGrantedPermissions: ${e.message}"); emptySet() }
    }

    /** True if ANY requested Health Connect read permission is granted (supports partial grants). */
    suspend fun hasAnyPermissions(): Boolean {
        val granted = getGrantedPermissions()
        return requiredPermissions.any { it in granted }
    }

    suspend fun hasPermissions(): Boolean = hasAnyPermissions()

    // ── Live snapshot StateFlow ───────────────────────────────────────────────

    private val _liveSnapshot = MutableStateFlow<HealthSnapshot?>(null)
    val liveSnapshot: StateFlow<HealthSnapshot?> = _liveSnapshot.asStateFlow()

    /** Publishes an aggregated snapshot (e.g., Health Connect + Device Sensor fallback) to observers. */
    fun publishSnapshot(snapshot: HealthSnapshot) {
        _liveSnapshot.value = snapshot
    }

    // ── 2-ring fetch — retry once with fresh client on failure ────────────────

    private suspend fun <T> hcFetch(block: suspend (HealthConnectClient) -> T): T? {
        repeat(2) { ring ->
            val c = freshClient() ?: return null
            try { return block(c) }
            catch (e: Exception) {
                Log.w(TAG, "hcFetch ring $ring: ${e.message}")
                if (ring == 0) delay(300L)
            }
        }
        return null
    }

    /** hcFetch with per-call timeout so no single read can block the snapshot. */
    private suspend fun <T> hcFetchTimed(timeoutMs: Long = 8_000L, block: suspend (HealthConnectClient) -> T): T? =
        withTimeoutOrNull(timeoutMs) { hcFetch(block) }

    // ── Time helpers ──────────────────────────────────────────────────────────

    private val zone get() = ZoneId.systemDefault()

    private fun todayStart(): Instant = LocalDate.now(zone).atStartOfDay(zone).toInstant()
    private fun now(): Instant = Instant.now()
    private fun yesterdayNoon(): Instant =
        LocalDate.now(zone).minusDays(1).atTime(12, 0).atZone(zone).toInstant()
    private fun today6am(): Instant =
        LocalDate.now(zone).atTime(6, 0).atZone(zone).toInstant()
    private fun todayNoon(): Instant =
        LocalDate.now(zone).atTime(12, 0).atZone(zone).toInstant()

    // ── Steps ─────────────────────────────────────────────────────────────────

    suspend fun readStepsToday(): Long = withContext(Dispatchers.IO) {
        hcFetchTimed { c ->
            c.readRecords(ReadRecordsRequest(StepsRecord::class,
                TimeRangeFilter.between(todayStart(), now()))).records.sumOf { it.count }
        } ?: -1L
    }

    // ── Sleep — data classes ──────────────────────────────────────────────────

    data class SleepStageSegment(
        val stage: Int, // 0=awake, 1=rem, 2=light, 3=deep
        val startFraction: Float,
        val endFraction: Float,
    )

    data class SleepStageBreakdown(
        val totalMinutes:       Long,
        val actualMinutes:      Long,
        val deepMinutes:        Long,
        val remMinutes:         Long,
        val lightMinutes:       Long,
        val awakMinutes:        Long,
        val efficiency:         Int,
        val sessionStart:       Instant?,
        val sessionEnd:         Instant?,
        val hasStageData:       Boolean,
        val segments:           List<SleepStageSegment> = emptyList(),
        val officialSleepScore: Int? = null,
    )

    enum class SleepDisplayMode { YESTERDAY_NIGHT, TODAY_NAP }

    data class SleepResult(
        val primary:   SleepStageBreakdown?,
        val mode:      SleepDisplayMode,
        val todayNaps: List<SleepStageBreakdown> = emptyList(),
        val napCount:  Int = 0
    )

    // ── Sleep — helpers ───────────────────────────────────────────────────────

    private fun breakdown(s: SleepSessionRecord): SleepStageBreakdown {
        val bed = Duration.between(s.startTime, s.endTime).toMinutes()
        if (s.stages.isEmpty())
            return SleepStageBreakdown(bed, bed, 0L, 0L, 0L, 0L, 100, s.startTime, s.endTime, false)
        var actual = 0L; var deep = 0L; var rem = 0L; var light = 0L; var awak = 0L
        val totalSec = Duration.between(s.startTime, s.endTime).seconds.coerceAtLeast(1L).toFloat()
        val segs = mutableListOf<SleepStageSegment>()
        for (st in s.stages.sortedBy { it.startTime }) {
            val m = Duration.between(st.startTime, st.endTime).toMinutes()
            val mapped = when (st.stage) {
                SleepSessionRecord.STAGE_TYPE_DEEP       -> { deep  += m; actual += m; 3 }
                SleepSessionRecord.STAGE_TYPE_REM        -> { rem   += m; actual += m; 1 }
                SleepSessionRecord.STAGE_TYPE_LIGHT      -> { light += m; actual += m; 2 }
                SleepSessionRecord.STAGE_TYPE_SLEEPING   -> {              actual += m; 2 }
                SleepSessionRecord.STAGE_TYPE_AWAKE,
                SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> { awak  += m; 0 }
                else                                     -> 2
            }
            val sf = (Duration.between(s.startTime, st.startTime).seconds / totalSec).coerceIn(0f, 1f)
            val ef = (Duration.between(s.startTime, st.endTime).seconds / totalSec).coerceIn(sf, 1f)
            segs.add(SleepStageSegment(mapped, sf, ef))
        }
        val eff = if (bed > 0) ((actual * 100) / bed).toInt().coerceIn(0, 100) else 0
        return SleepStageBreakdown(bed, actual, deep, rem, light, awak, eff, s.startTime, s.endTime, true, segs)
    }

    /** Merge sessions whose gap ≤ 30 min into chains; return the chain with most actual sleep. */
    private fun mergeAndPickBest(sessions: List<SleepSessionRecord>): SleepStageBreakdown? {
        if (sessions.isEmpty()) return null
        val sorted = sessions.sortedBy { it.startTime }
        val chains = mutableListOf<MutableList<SleepSessionRecord>>()
        var cur = mutableListOf(sorted[0])
        for (i in 1 until sorted.size) {
            val gap = Duration.between(sorted[i - 1].endTime, sorted[i].startTime).toMinutes()
            if (gap <= 30) cur.add(sorted[i]) else { chains.add(cur); cur = mutableListOf(sorted[i]) }
        }
        chains.add(cur)
        return chains.map { chain ->
            val parts = chain.map { breakdown(it) }
            val first = chain.first().startTime; val last = chain.last().endTime
            val total = Duration.between(first, last).toMinutes()
            val act = parts.sumOf { it.actualMinutes }
            val eff = if (total > 0) ((act * 100) / total).toInt().coerceIn(0, 100) else 0
            SleepStageBreakdown(total, act, parts.sumOf { it.deepMinutes }, parts.sumOf { it.remMinutes },
                parts.sumOf { it.lightMinutes }, parts.sumOf { it.awakMinutes }, eff,
                first, last, parts.any { it.hasStageData },
                parts.firstOrNull { it.segments.isNotEmpty() }?.segments.orEmpty())
        }.maxByOrNull { it.actualMinutes }
    }

    /** Combine a flat list of breakdowns into one aggregate block. */
    private fun combine(parts: List<SleepStageBreakdown>, start: Instant?, end: Instant?): SleepStageBreakdown? {
        if (parts.isEmpty()) return null
        val total = if (start != null && end != null) Duration.between(start, end).toMinutes()
                    else parts.sumOf { it.totalMinutes }
        val act = parts.sumOf { it.actualMinutes }
        val eff = if (total > 0) ((act * 100) / total).toInt().coerceIn(0, 100) else 0
        return SleepStageBreakdown(total, act, parts.sumOf { it.deepMinutes }, parts.sumOf { it.remMinutes },
            parts.sumOf { it.lightMinutes }, parts.sumOf { it.awakMinutes }, eff,
            start ?: parts.first().sessionStart, end ?: parts.last().sessionEnd,
            parts.any { it.hasStageData },
            parts.firstOrNull { it.segments.isNotEmpty() }?.segments.orEmpty())
    }

    // ── Sleep — main read ─────────────────────────────────────────────────────

    suspend fun readSleep(): SleepResult? = withContext(Dispatchers.IO) {
        // Look back 36–48h so right after midnight (e.g. 00:44 AM) last night's sleep still shows!
        val lookbackStart = LocalDate.now(zone).minusDays(2).atTime(12, 0).atZone(zone).toInstant()
        val allRecords = hcFetchTimed { c ->
            c.readRecords(
                ReadRecordsRequest(
                    SleepSessionRecord::class,
                    TimeRangeFilter.between(lookbackStart, now()),
                )
            ).records
        } ?: return@withContext null

        if (allRecords.isEmpty()) return@withContext null

        val yesterday6pm = LocalDate.now(zone).minusDays(1).atTime(18, 0).atZone(zone).toInstant()
        val today9am = LocalDate.now(zone).atTime(9, 0).atZone(zone).toInstant()
        val today10am = LocalDate.now(zone).atTime(10, 0).atZone(zone).toInstant()

        // Daytime nap: started at/after 10:00 AM today (or >= 09:00 AM ending after noon) and lasted 20..240 min
        val napBreakdowns = allRecords
            .filter { r ->
                val mins = Duration.between(r.startTime, r.endTime).toMinutes()
                val isDaytimeStart = r.startTime >= today10am || (r.startTime >= today9am && r.endTime >= todayNoon())
                isDaytimeStart && mins in 20L..240L
            }
            .map { breakdown(it) }
            .filter { it.actualMinutes >= 20L }
            .sortedBy { it.sessionStart }

        // Overnight sleep: started between yesterday 18:00 and today 09:59 (even if wake-up is after 06:00 AM!)
        val nightRecords = allRecords.filter { r ->
            r.startTime >= yesterday6pm && r.startTime < today10am
        }.ifEmpty {
            // Fallback: longest session outside daytime naps
            val napStarts = napBreakdowns.mapNotNull { it.sessionStart }.toSet()
            allRecords.filter { it.startTime !in napStarts }
        }

        val nightPrimary = if (nightRecords.isNotEmpty()) {
            val sorted = nightRecords.sortedBy { it.startTime }
            val allParts = sorted.map { breakdown(it) }
            val merged = mergeAndPickBest(nightRecords)
            val combined = combine(allParts, sorted.first().startTime, sorted.last().endTime)
            when {
                merged == null -> combined
                combined == null -> merged
                combined.actualMinutes >= merged.actualMinutes -> combined
                else -> merged
            }?.takeIf { it.actualMinutes >= 15L }
        } else null

        if (nightPrimary != null) {
            Log.d(TAG, "sleep: YESTERDAY_NIGHT ${nightRecords.size} sessions actual=${nightPrimary.actualMinutes}min eff=${nightPrimary.efficiency}%")
            return@withContext SleepResult(
                primary = nightPrimary,
                mode = SleepDisplayMode.YESTERDAY_NIGHT,
                todayNaps = napBreakdowns,
                napCount = napBreakdowns.size,
            )
        }

        if (napBreakdowns.isNotEmpty()) {
            val primary = combine(napBreakdowns, napBreakdowns.first().sessionStart, napBreakdowns.last().sessionEnd)
            Log.d(TAG, "sleep: TODAY_NAP ${napBreakdowns.size} naps actual=${primary?.actualMinutes}min")
            return@withContext SleepResult(primary, SleepDisplayMode.TODAY_NAP, napBreakdowns, napBreakdowns.size)
        }

        null
    }

    // ── Heart Rate ────────────────────────────────────────────────────────────

    data class HeartRateResult(
        val restingBpm: Int,
        val maxBpm: Int,
        val minBpm: Int,
        val latestBpm: Int,
        val avgBpm: Int
    )

    suspend fun readHeartRateToday(): HeartRateResult? = withContext(Dispatchers.IO) {
        val records = hcFetchTimed { c ->
            c.readRecords(ReadRecordsRequest(HeartRateRecord::class,
                TimeRangeFilter.between(todayStart(), now()))).records
        } ?: return@withContext null
        val samples = records.flatMap { it.samples }
        if (samples.isEmpty()) return@withContext null
        val bpms = samples.map { it.beatsPerMinute }.sorted()
        HeartRateResult(
            restingBpm = bpms[(bpms.size * 0.10).toInt().coerceAtLeast(0)].toInt(),
            maxBpm     = bpms.last().toInt(),
            minBpm     = bpms.first().toInt(),
            latestBpm  = samples.last().beatsPerMinute.toInt(),
            avgBpm     = (bpms.sum() / bpms.size).toInt()
        )
    }

    // ── Calories ──────────────────────────────────────────────────────────────

    suspend fun readCaloriesToday(): Double = withContext(Dispatchers.IO) {
        hcFetchTimed { c ->
            c.readRecords(ReadRecordsRequest(TotalCaloriesBurnedRecord::class,
                TimeRangeFilter.between(todayStart(), now()))).records.sumOf { it.energy.inKilocalories }
        } ?: -1.0
    }

    // ── Distance ──────────────────────────────────────────────────────────────

    suspend fun readDistanceTodayKm(): Double = withContext(Dispatchers.IO) {
        hcFetchTimed { c ->
            c.readRecords(ReadRecordsRequest(DistanceRecord::class,
                TimeRangeFilter.between(todayStart(), now()))).records.sumOf { it.distance.inKilometers }
        } ?: -1.0
    }

    // ── Blood Oxygen ──────────────────────────────────────────────────────────

    suspend fun readLatestSpO2(): Double? = withContext(Dispatchers.IO) {
        hcFetchTimed { c ->
            c.readRecords(ReadRecordsRequest(OxygenSaturationRecord::class,
                TimeRangeFilter.between(todayStart(), now()))).records.lastOrNull()?.percentage?.value
        }
    }

    // ── Native sensors ────────────────────────────────────────────────────────

    suspend fun readNativeSteps(): Long = withContext(Dispatchers.IO) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return@withContext -1L
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return@withContext -1L
        withTimeoutOrNull(3_000L) {
            suspendCancellableCoroutine { cont ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(e: SensorEvent) {
                        sm.unregisterListener(this)
                        if (cont.isActive) cont.resume(e.values[0].toLong())
                    }
                    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
                }
                cont.invokeOnCancellation { sm.unregisterListener(listener) }
                sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_FASTEST)
            }
        } ?: -1L
    }

    fun readBatteryLevel(): Int =
        (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1

    fun readBatteryCharging(): Boolean =
        (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)?.isCharging ?: false

    // ── Composite snapshot — ALL reads in parallel, per-read timeout ──────────

    data class HealthSnapshot(
        val steps:           Long             = -1L,
        val calories:        Double           = -1.0,
        val distanceKm:      Double           = -1.0,
        val spO2:            Double?          = null,
        val heartRate:       HeartRateResult? = null,
        val sleep:           SleepResult?     = null,
        val energyScore:     Int?             = null,
        val sleepScore:      Int?             = null,
        val batteryLevel:    Int              = -1,
        val batteryCharging: Boolean          = false,
        val source:          String           = "health_connect",
    )

    /**
     * Builds a full snapshot immediately.
     * • All HC reads fire in PARALLEL via coroutineScope + async.
     * • Each read has its own 8s timeout and 2-ring retry.
     * • Battery reads are instant (no timeout needed).
     * • Partial snapshot returned even if some reads fail.
     * • Result pushed to [liveSnapshot] StateFlow for UI observers.
     */
    suspend fun snapshot(): HealthSnapshot = withContext(Dispatchers.IO) {
        val bat   = readBatteryLevel()
        val charg = readBatteryCharging()

        val available = isAvailable
        val granted = if (available) getGrantedPermissions() else emptySet()
        val anyPermOk = requiredPermissions.any { it in granted }
        Log.d(TAG, "snapshot START: HC=$available granted=${granted.size}/${requiredPermissions.size} bat=$bat%")

        if (!available || !anyPermOk) {
            val snap = HealthSnapshot(
                batteryLevel = bat,
                batteryCharging = charg,
                source = if (!available) "native_no_hc" else "native_no_perm",
            )
            _liveSnapshot.value = snap
            Log.d(TAG, "snapshot DONE (native-only): $snap")
            return@withContext snap
        }

        val canSteps = HealthPermission.getReadPermission(StepsRecord::class) in granted
        val canActiveCals = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted
        val canTotalCals = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in granted
        val canDist = HealthPermission.getReadPermission(DistanceRecord::class) in granted
        val canSpo2 = HealthPermission.getReadPermission(OxygenSaturationRecord::class) in granted
        val canHr = HealthPermission.getReadPermission(HeartRateRecord::class) in granted
        val canSleep = HealthPermission.getReadPermission(SleepSessionRecord::class) in granted

        // All granted reads fire in parallel — partial permissions are fully respected!
        val snap = coroutineScope {
            val dSteps = async {
                if (!canSteps) -1L
                else hcFetchTimed { c ->
                    val recs = c.readRecords(ReadRecordsRequest(StepsRecord::class, TimeRangeFilter.between(todayStart(), now()))).records
                    if (recs.isEmpty()) -1L else recs.sumOf { it.count }
                } ?: -1L
            }
            val dCals = async {
                val active = if (canActiveCals) {
                    hcFetchTimed { c ->
                        val recs = c.readRecords(ReadRecordsRequest(ActiveCaloriesBurnedRecord::class, TimeRangeFilter.between(todayStart(), now()))).records
                        if (recs.isEmpty()) -1.0 else recs.sumOf { it.energy.inKilocalories }
                    } ?: -1.0
                } else -1.0
                if (active >= 0.0) active
                else if (canTotalCals) {
                    hcFetchTimed { c ->
                        val recs = c.readRecords(ReadRecordsRequest(TotalCaloriesBurnedRecord::class, TimeRangeFilter.between(todayStart(), now()))).records
                        if (recs.isEmpty()) -1.0 else recs.sumOf { it.energy.inKilocalories }
                    } ?: -1.0
                } else -1.0
            }
            val dDist = async {
                if (!canDist) -1.0
                else hcFetchTimed { c ->
                    val recs = c.readRecords(ReadRecordsRequest(DistanceRecord::class, TimeRangeFilter.between(todayStart(), now()))).records
                    if (recs.isEmpty()) -1.0 else recs.sumOf { it.distance.inKilometers }
                } ?: -1.0
            }
            val dSpo2 = async {
                if (!canSpo2) null
                else hcFetchTimed { c ->
                    c.readRecords(ReadRecordsRequest(OxygenSaturationRecord::class, TimeRangeFilter.between(todayStart(), now()))).records.lastOrNull()?.percentage?.value
                }
            }
            val dHr = async { if (canHr) readHeartRateToday() else null }
            val dSleep = async { if (canSleep) readSleep() else null }

            HealthSnapshot(
                steps           = dSteps.await(),
                calories        = dCals.await(),
                distanceKm      = dDist.await(),
                spO2            = dSpo2.await(),
                heartRate       = dHr.await(),
                sleep           = dSleep.await(),
                batteryLevel    = bat,
                batteryCharging = charg,
                source          = "health_connect",
            )
        }

        _liveSnapshot.value = snap
        Log.d(TAG, "snapshot DONE: steps=${snap.steps} sleep=${snap.sleep?.mode}/" +
              "${snap.sleep?.primary?.actualMinutes}min hr=${snap.heartRate?.latestBpm}bpm bat=$bat%")
        snap
    }
}
