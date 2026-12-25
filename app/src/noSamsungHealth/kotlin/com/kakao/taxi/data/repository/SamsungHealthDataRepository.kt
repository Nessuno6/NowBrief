package com.kakao.taxi.data.repository

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Open-source no-op stub compiled when Samsung's proprietary `samsung-health-data-api-*.aar`
 * is not present in `app/libs/`. Drop the AAR into `app/libs/` to enable native Samsung Health
 * Energy Score & Sleep Score reads automatically.
 */
class SamsungHealthDataRepository(@Suppress("UNUSED_PARAMETER") context: Context) {
    val isSdkBundled: Boolean = false
    val isSamsungHealthInstalled: Boolean = false

    private val _status = MutableStateFlow(SamsungHealthStatus(isSdkBundled = false))
    val status: StateFlow<SamsungHealthStatus> = _status.asStateFlow()

    suspend fun hasAnyPermissions(): Boolean = false

    suspend fun requestPermissions(@Suppress("UNUSED_PARAMETER") activity: Activity): Boolean = false

    suspend fun readSnapshot(): SamsungHealthSnapshot? = null
}
