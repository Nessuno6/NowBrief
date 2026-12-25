package com.kakao.taxi.data.repository

/**
 * Runtime status of the optional Samsung Health Data SDK bridge.
 */
data class SamsungHealthStatus(
    val isSdkBundled: Boolean = false,
    val isSamsungHealthInstalled: Boolean = false,
    val hasPermissions: Boolean = false,
    val needsDeveloperMode: Boolean = false,
    val lastError: String? = null,
)

/**
 * Snapshot read directly from Samsung Health's local HealthDataStore
 * (including proprietary Energy Score and Sleep Score unavailable in Health Connect).
 */
data class SamsungHealthSnapshot(
    val energyScore: Int? = null,
    val sleepScore: Int? = null,
    val sleep: HealthConnectRepository.SleepResult? = null,
    val steps: Long = -1L,
    val activeCalories: Double = -1.0,
    val distanceKm: Double = -1.0,
    val heartRate: HealthConnectRepository.HeartRateResult? = null,
    val spO2: Double? = null,
    val hasAnyData: Boolean = false,
)
