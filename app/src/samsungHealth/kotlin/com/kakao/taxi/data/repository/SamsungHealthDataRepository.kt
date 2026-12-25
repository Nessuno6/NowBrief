package com.kakao.taxi.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.error.AuthorizationException
import com.samsung.android.sdk.health.data.error.HealthDataException
import com.samsung.android.sdk.health.data.error.ResolvablePlatformException
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.DataType
import com.samsung.android.sdk.health.data.request.DataTypes
import com.samsung.android.sdk.health.data.request.LocalDateFilter
import com.samsung.android.sdk.health.data.request.LocalTimeFilter
import com.samsung.android.sdk.health.data.request.Ordering
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Direct Samsung Health Data SDK (v1.1.0) client.
 * Reads proprietary Samsung Health Energy Score & Sleep Score (plus Sleep stages,
 * Steps, Active Calories, Distance, Heart Rate, and SpO₂) straight from Samsung Health.
 *
 * Works locally without partner approval when Samsung Health Developer Mode is enabled
 * (Samsung Health → Settings → About Samsung Health → tap version 10×).
 */
class SamsungHealthDataRepository(private val context: Context) {

    companion object {
        private const val TAG = "SamsungHealthSDK"
        private const val SHEALTH_PKG = "com.sec.android.app.shealth"
    }

    val isSdkBundled: Boolean = true

    val isSamsungHealthInstalled: Boolean
        get() = runCatching {
            context.packageManager.getPackageInfo(SHEALTH_PKG, 0)
            true
        }.getOrDefault(false)

    private val _status = MutableStateFlow(
        SamsungHealthStatus(
            isSdkBundled = true,
            isSamsungHealthInstalled = isSamsungHealthInstalled,
        )
    )
    val status: StateFlow<SamsungHealthStatus> = _status.asStateFlow()

    private val requiredPermissions: Set<Permission> = setOf(
        Permission.of(DataTypes.ENERGY_SCORE, AccessType.READ),
        Permission.of(DataTypes.SLEEP, AccessType.READ),
        Permission.of(DataTypes.STEPS, AccessType.READ),
        Permission.of(DataTypes.ACTIVITY_SUMMARY, AccessType.READ),
        Permission.of(DataTypes.HEART_RATE, AccessType.READ),
        Permission.of(DataTypes.BLOOD_OXYGEN, AccessType.READ),
    )

    private fun getStoreOrNull(): HealthDataStore? =
        if (isSamsungHealthInstalled) {
            runCatching { HealthDataService.getStore(context) }
                .onFailure { Log.w(TAG, "getStore failed: ${it.message}") }
                .getOrNull()
        } else null

    suspend fun getGrantedPermissions(): Set<Permission> = withContext(Dispatchers.IO) {
        val store = getStoreOrNull() ?: return@withContext emptySet()
        try {
            val granted = withTimeoutOrNull(6_000L) {
                store.getGrantedPermissions(requiredPermissions)
            } ?: emptySet()
            _status.value = SamsungHealthStatus(
                isSdkBundled = true,
                isSamsungHealthInstalled = true,
                hasPermissions = granted.isNotEmpty(),
                needsDeveloperMode = false,
                lastError = null,
            )
            granted
        } catch (e: AuthorizationException) {
            Log.w(TAG, "Samsung Health authorization error (${e.errorCode}): ${e.errorMessage}")
            _status.value = SamsungHealthStatus(
                isSdkBundled = true,
                isSamsungHealthInstalled = true,
                hasPermissions = false,
                needsDeveloperMode = true,
                lastError = "Enable Developer Mode in Samsung Health (Settings → About Samsung Health → tap version 10×).",
            )
            emptySet()
        } catch (e: HealthDataException) {
            Log.w(TAG, "Samsung Health error (${e.errorCode}): ${e.errorMessage}")
            val errMsg = e.errorMessage
            _status.value = SamsungHealthStatus(
                isSdkBundled = true,
                isSamsungHealthInstalled = true,
                hasPermissions = false,
                needsDeveloperMode = errMsg.contains("developer", true) ||
                    errMsg.contains("unauthorized", true) ||
                    errMsg.contains("permission", true),
                lastError = errMsg.ifBlank { e.message },
            )
            emptySet()
        } catch (e: Exception) {
            Log.w(TAG, "getGrantedPermissions unexpected: ${e.message}")
            emptySet()
        }
    }

    suspend fun hasAnyPermissions(): Boolean = getGrantedPermissions().isNotEmpty()

    /**
     * Opens Samsung Health's native permission sheet for Energy Score, Sleep, Steps,
     * Activity Summary, Heart Rate, and Blood Oxygen.
     */
    suspend fun requestPermissions(activity: Activity): Boolean = withContext(Dispatchers.Main) {
        val store = getStoreOrNull() ?: return@withContext false
        try {
            val granted = store.requestPermissions(requiredPermissions, activity)
            val ok = granted.isNotEmpty()
            _status.value = SamsungHealthStatus(
                isSdkBundled = true,
                isSamsungHealthInstalled = true,
                hasPermissions = ok,
                needsDeveloperMode = false,
                lastError = if (ok) null else "No Samsung Health permissions were granted.",
            )
            ok
        } catch (e: ResolvablePlatformException) {
            Log.w(TAG, "ResolvablePlatformException (${e.errorCode}): ${e.errorMessage}")
            if (e.hasResolution) {
                runCatching { e.resolve(activity) }
            }
            _status.value = SamsungHealthStatus(
                isSdkBundled = true,
                isSamsungHealthInstalled = true,
                hasPermissions = false,
                needsDeveloperMode = false,
                lastError = e.errorMessage.ifBlank { "Samsung Health requires setup or update." },
            )
            false
        } catch (e: AuthorizationException) {
            Log.w(TAG, "AuthorizationException (${e.errorCode}): ${e.errorMessage}")
            _status.value = SamsungHealthStatus(
                isSdkBundled = true,
                isSamsungHealthInstalled = true,
                hasPermissions = false,
                needsDeveloperMode = true,
                lastError = "Turn on Developer Mode in Samsung Health (Settings → About Samsung Health → tap version 10×), then try again.",
            )
            false
        } catch (e: HealthDataException) {
            Log.w(TAG, "HealthDataException (${e.errorCode}): ${e.errorMessage}")
            _status.value = SamsungHealthStatus(
                isSdkBundled = true,
                isSamsungHealthInstalled = true,
                hasPermissions = false,
                needsDeveloperMode = true,
                lastError = e.errorMessage.ifBlank { "Samsung Health connection failed (${e.errorCode})." },
            )
            false
        } catch (e: Exception) {
            Log.e(TAG, "requestPermissions failed: ${e.message}", e)
            _status.value = _status.value.copy(lastError = e.message)
            false
        }
    }

    /**
     * Reads all granted metrics from Samsung Health in parallel.
     */
    suspend fun readSnapshot(): SamsungHealthSnapshot? = withContext(Dispatchers.IO) {
        val store = getStoreOrNull() ?: return@withContext null
        val granted = getGrantedPermissions()
        if (granted.isEmpty()) return@withContext null

        val canEnergy = Permission.of(DataTypes.ENERGY_SCORE, AccessType.READ) in granted
        val canSleep = Permission.of(DataTypes.SLEEP, AccessType.READ) in granted
        val canSteps = Permission.of(DataTypes.STEPS, AccessType.READ) in granted
        val canActivity = Permission.of(DataTypes.ACTIVITY_SUMMARY, AccessType.READ) in granted
        val canHr = Permission.of(DataTypes.HEART_RATE, AccessType.READ) in granted
        val canSpo2 = Permission.of(DataTypes.BLOOD_OXYGEN, AccessType.READ) in granted

        val today = LocalDate.now()
        val startOfToday = today.atStartOfDay()
        val nowLocal = LocalDateTime.now()
        // Look back 36–48h so right after midnight (e.g. 00:44 AM) last night's Sleep Score still appears!
        val sleepLookbackStart = today.minusDays(2).atTime(12, 0)

        coroutineScope {
            val dEnergy = async { if (canEnergy) readEnergyScore(store, today) else null }
            val dSleep = async { if (canSleep) readSleepWithScore(store, sleepLookbackStart, nowLocal) else null }
            val dSteps = async { if (canSteps) readStepsToday(store, startOfToday, nowLocal) else -1L }
            val dActivity = async { if (canActivity) readActivityToday(store, startOfToday, nowLocal) else (-1.0 to -1.0) }
            val dHr = async { if (canHr) readHeartRateToday(store, startOfToday, nowLocal) else null }
            val dSpo2 = async { if (canSpo2) readLatestSpO2(store, startOfToday, nowLocal) else null }

            val energyScore = dEnergy.await()
            val sleepPair = dSleep.await()
            val steps = dSteps.await()
            val (activeCals, distKm) = dActivity.await()
            val hr = dHr.await()
            val spo2 = dSpo2.await()

            val anyData = energyScore != null ||
                sleepPair != null ||
                steps >= 0L ||
                activeCals >= 0.0 ||
                distKm >= 0.0 ||
                hr != null ||
                spo2 != null

            Log.d(
                TAG,
                "SamsungHealth snapshot: energyScore=$energyScore sleepScore=${sleepPair?.first} " +
                    "sleepMin=${sleepPair?.second?.primary?.actualMinutes} steps=$steps hr=${hr?.latestBpm} spo2=$spo2",
            )

            SamsungHealthSnapshot(
                energyScore = energyScore,
                sleepScore = sleepPair?.first,
                sleep = sleepPair?.second,
                steps = steps,
                activeCalories = activeCals,
                distanceKm = distKm,
                heartRate = hr,
                spO2 = spo2,
                hasAnyData = anyData,
            )
        }
    }

    private suspend fun readEnergyScore(store: HealthDataStore, today: LocalDate): Int? =
        withTimeoutOrNull(6_000L) {
            runCatching {
                val req = DataTypes.ENERGY_SCORE.readDataRequestBuilder
                    .setLocalDateFilter(LocalDateFilter.of(today.minusDays(1), today.plusDays(1)))
                    .setOrdering(Ordering.DESC)
                    .setLimit(5)
                    .build()
                val list = store.readData(req).dataList
                // Prefer today's Energy Score; fall back to most recent (e.g. just past midnight)
                val zone = ZoneId.systemDefault()
                val todayPoint = list.firstOrNull { it.startTime.atZone(zone).toLocalDate() == today }
                val chosen = todayPoint ?: list.firstOrNull()
                chosen?.getValue(DataType.EnergyScoreType.ENERGY_SCORE)?.roundToInt()?.takeIf { it in 1..100 }
            }.onFailure { Log.w(TAG, "readEnergyScore failed: ${it.message}") }.getOrNull()
        }

    private suspend fun readSleepWithScore(
        store: HealthDataStore,
        yesterdayNoon: LocalDateTime,
        nowLocal: LocalDateTime,
    ): Pair<Int?, HealthConnectRepository.SleepResult>? = withTimeoutOrNull(6_000L) {
        runCatching {
            val req = DataTypes.SLEEP.readDataRequestBuilder
                .setLocalTimeFilter(LocalTimeFilter.of(yesterdayNoon, nowLocal))
                .setOrdering(Ordering.DESC)
                .setLimit(10)
                .build()
            val points = store.readData(req).dataList
            if (points.isEmpty()) return@runCatching null

            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val today10am = today.atTime(10, 0).atZone(zone).toInstant()

            // Pick the most recent substantial sleep session (>= 60m) in the last 36-48h
            // (so after midnight 00:44 AM, last night's official Sleep Score is still displayed!)
            val substantial = points.filter { p ->
                val mins = p.getValue(DataType.SleepType.DURATION)?.toMinutes()
                    ?: Duration.between(p.startTime, p.endTime ?: p.startTime).toMinutes()
                mins >= 60L
            }.ifEmpty { points }

            val bestPoint = substantial.maxByOrNull { it.endTime ?: it.startTime } ?: return@runCatching null

            val officialScore = bestPoint.getValue(DataType.SleepType.SLEEP_SCORE)?.takeIf { it in 1..100 }
            val startInstant = bestPoint.startTime
            val endInstant = bestPoint.endTime ?: startInstant
            val bedMinutes = Duration.between(startInstant, endInstant).toMinutes().coerceAtLeast(0L)
            val durationMin = bestPoint.getValue(DataType.SleepType.DURATION)?.toMinutes() ?: bedMinutes

            val sessions = bestPoint.getValue(DataType.SleepType.SESSIONS).orEmpty()
            var deep = 0L
            var rem = 0L
            var light = 0L
            var awake = 0L
            var actualFromStages = 0L
            val segments = mutableListOf<HealthConnectRepository.SleepStageSegment>()
            val totalSec = Duration.between(startInstant, endInstant).seconds.coerceAtLeast(1L).toFloat()

            sessions.flatMap { it.stages.orEmpty() }
                .sortedBy { it.startTime }
                .forEach { st ->
                    val mins = Duration.between(st.startTime, st.endTime).toMinutes().coerceAtLeast(0L)
                    val mapped = when (st.stage) {
                        DataType.SleepType.StageType.DEEP -> {
                            deep += mins; actualFromStages += mins; 3
                        }
                        DataType.SleepType.StageType.REM -> {
                            rem += mins; actualFromStages += mins; 1
                        }
                        DataType.SleepType.StageType.LIGHT -> {
                            light += mins; actualFromStages += mins; 2
                        }
                        DataType.SleepType.StageType.AWAKE -> {
                            awake += mins; 0
                        }
                        else -> {
                            actualFromStages += mins; 2
                        }
                    }
                    val sf = (Duration.between(startInstant, st.startTime).seconds / totalSec).coerceIn(0f, 1f)
                    val ef = (Duration.between(startInstant, st.endTime).seconds / totalSec).coerceIn(sf, 1f)
                    segments.add(HealthConnectRepository.SleepStageSegment(mapped, sf, ef))
                }

            val hasStages = segments.isNotEmpty()
            val actualMins = if (hasStages && actualFromStages > 0L) actualFromStages else durationMin
            val eff = if (bedMinutes > 0L) ((actualMins * 100L) / bedMinutes).toInt().coerceIn(0, 100) else 100

            val breakdown = HealthConnectRepository.SleepStageBreakdown(
                totalMinutes = bedMinutes.coerceAtLeast(actualMins),
                actualMinutes = actualMins,
                deepMinutes = deep,
                remMinutes = rem,
                lightMinutes = light,
                awakMinutes = awake,
                efficiency = eff,
                sessionStart = startInstant,
                sessionEnd = endInstant,
                hasStageData = hasStages,
                segments = segments,
                officialSleepScore = officialScore,
            )
            val mode = if (startInstant >= today10am) {
                HealthConnectRepository.SleepDisplayMode.TODAY_NAP
            } else {
                HealthConnectRepository.SleepDisplayMode.YESTERDAY_NIGHT
            }
            officialScore to HealthConnectRepository.SleepResult(primary = breakdown, mode = mode)
        }.onFailure { Log.w(TAG, "readSleepWithScore failed: ${it.message}") }.getOrNull()
    }

    private suspend fun readStepsToday(
        store: HealthDataStore,
        startOfToday: LocalDateTime,
        nowLocal: LocalDateTime,
    ): Long = withTimeoutOrNull(6_000L) {
        runCatching {
            val req = DataType.StepsType.TOTAL.requestBuilder
                .setLocalTimeFilter(LocalTimeFilter.of(startOfToday, nowLocal))
                .build()
            val list = store.aggregateData(req).dataList
            if (list.isEmpty()) -1L else list.sumOf { it.value ?: 0L }
        }.onFailure { Log.w(TAG, "readStepsToday failed: ${it.message}") }.getOrDefault(-1L)
    } ?: -1L

    private suspend fun readActivityToday(
        store: HealthDataStore,
        startOfToday: LocalDateTime,
        nowLocal: LocalDateTime,
    ): Pair<Double, Double> = withTimeoutOrNull(6_000L) {
        val cals = runCatching {
            val req = DataType.ActivitySummaryType.TOTAL_ACTIVE_CALORIES_BURNED.requestBuilder
                .setLocalTimeFilter(LocalTimeFilter.of(startOfToday, nowLocal))
                .build()
            val list = store.aggregateData(req).dataList
            if (list.isEmpty()) -1.0 else list.sumOf { (it.value ?: 0f).toDouble() }
        }.getOrDefault(-1.0)

        val distKm = runCatching {
            val req = DataType.ActivitySummaryType.TOTAL_DISTANCE.requestBuilder
                .setLocalTimeFilter(LocalTimeFilter.of(startOfToday, nowLocal))
                .build()
            val list = store.aggregateData(req).dataList
            if (list.isEmpty()) -1.0
            else {
                // Samsung Health TOTAL_DISTANCE is reported in meters
                val meters = list.sumOf { (it.value ?: 0f).toDouble() }
                meters / 1000.0
            }
        }.getOrDefault(-1.0)

        cals to distKm
    } ?: (-1.0 to -1.0)

    private suspend fun readHeartRateToday(
        store: HealthDataStore,
        startOfToday: LocalDateTime,
        nowLocal: LocalDateTime,
    ): HealthConnectRepository.HeartRateResult? = withTimeoutOrNull(6_000L) {
        runCatching {
            val req = DataTypes.HEART_RATE.readDataRequestBuilder
                .setLocalTimeFilter(LocalTimeFilter.of(startOfToday, nowLocal))
                .setOrdering(Ordering.ASC)
                .build()
            val bpms = store.readData(req).dataList
                .mapNotNull { it.getValue(DataType.HeartRateType.HEART_RATE)?.roundToInt() }
                .filter { it in 30..240 }
            if (bpms.isEmpty()) return@runCatching null
            val sorted = bpms.sorted()
            HealthConnectRepository.HeartRateResult(
                restingBpm = sorted[(sorted.size * 0.10).toInt().coerceAtLeast(0)],
                maxBpm = sorted.last(),
                minBpm = sorted.first(),
                latestBpm = bpms.last(),
                avgBpm = bpms.sum() / bpms.size,
            )
        }.onFailure { Log.w(TAG, "readHeartRateToday failed: ${it.message}") }.getOrNull()
    }

    private suspend fun readLatestSpO2(
        store: HealthDataStore,
        startOfToday: LocalDateTime,
        nowLocal: LocalDateTime,
    ): Double? = withTimeoutOrNull(6_000L) {
        runCatching {
            val req = DataTypes.BLOOD_OXYGEN.readDataRequestBuilder
                .setLocalTimeFilter(LocalTimeFilter.of(startOfToday, nowLocal))
                .setOrdering(Ordering.DESC)
                .setLimit(5)
                .build()
            store.readData(req).dataList
                .firstNotNullOfOrNull { it.getValue(DataType.BloodOxygenType.OXYGEN_SATURATION)?.toDouble() }
                ?.takeIf { it in 50.0..100.0 }
        }.onFailure { Log.w(TAG, "readLatestSpO2 failed: ${it.message}") }.getOrNull()
    }
}
