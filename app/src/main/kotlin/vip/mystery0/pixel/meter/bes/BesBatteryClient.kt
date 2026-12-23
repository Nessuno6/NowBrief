package com.kakao.taxi.bes

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import androidx.core.content.ContextCompat
import com.kakao.taxi.data.model.BesConnectionStatus
import com.kakao.taxi.data.model.BesDeviceBattery
import com.kakao.taxi.data.model.BesDevicesSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Client bridge to Better Ecosystem Services (`com.deangelis.betterecosystemservices`)
 * via its exported `BesDevicesProvider` (`content://com.deangelis.betterecosystemservices.devices/devices`).
 *
 * Respects explicit user permission before reading paired devices' battery levels
 * (both in-app consent and any runtime permission if declared by BES).
 */
class BesBatteryClient(private val context: Context) {

    fun isInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACKAGE_NAME, 0)
        true
    }.getOrDefault(false)

    /** Checks if BES itself defines a runtime permission and whether it is granted. */
    fun requiresSystemRuntimePermission(): Boolean = runCatching {
        val permInfo = context.packageManager.getPermissionInfo(PERMISSION_BES_DEVICES, 0)
        val isDangerous = (permInfo.protectionLevel and android.content.pm.PermissionInfo.PROTECTION_MASK_BASE) ==
            android.content.pm.PermissionInfo.PROTECTION_DANGEROUS
        isDangerous && ContextCompat.checkSelfPermission(context, PERMISSION_BES_DEVICES) != PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun openBesApp(): Boolean = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE_NAME)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    /**
     * Queries paired devices' battery levels & accessories from BES when [userConsentGranted] is true.
     * Optionally triggers a fresh sync via `BesDevicesProvider.METHOD_REFRESH`.
     */
    suspend fun fetchPairedBatteries(
        userConsentGranted: Boolean,
        triggerRefresh: Boolean = false,
    ): BesDevicesSnapshot = withContext(Dispatchers.IO) {
        if (!isInstalled()) {
            return@withContext BesDevicesSnapshot(status = BesConnectionStatus.NOT_INSTALLED)
        }
        if (!userConsentGranted || requiresSystemRuntimePermission()) {
            return@withContext BesDevicesSnapshot(status = BesConnectionStatus.PERMISSION_REQUIRED)
        }

        runCatching {
            val uri = Uri.parse("content://$AUTHORITY/devices")
            if (triggerRefresh) {
                runCatching {
                    context.contentResolver.call(uri, METHOD_REFRESH, null, null)
                }
            }

            val devices = mutableListOf<BesDeviceBattery>()
            var pluginInstalled = false
            var paired = false
            var paused = false
            var sharingEnabled = false
            var onlineCount = 0

            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                c.extras?.let { ex ->
                    pluginInstalled = ex.getBoolean("plugin_installed", false)
                    paired = ex.getBoolean("paired", false)
                    paused = ex.getBoolean("paused", false)
                    sharingEnabled = ex.getBoolean("sharing_enabled", false)
                    onlineCount = ex.getInt("online_count", 0)
                }
                while (c.moveToNext()) {
                    val peerName = c.getStringOrEmpty("peer_name")
                    val name = c.getStringOrEmpty("name").ifBlank { peerName }
                    val percent = c.getIntOrDefault("percent", -1)
                    if (name.isBlank() || percent !in 0..100) continue
                    devices.add(
                        BesDeviceBattery(
                            peerId = c.getStringOrEmpty("peer_id"),
                            peerName = peerName,
                            deviceName = name,
                            kind = c.getStringOrEmpty("kind"),
                            percent = percent,
                            charging = c.getIntOrDefault("charging", 0) == 1,
                            isSelf = c.getIntOrDefault("is_self", 0) == 1,
                            via = c.getStringOrEmpty("peer_via"),
                            casePercent = c.getIntOrDefault("case_percent", -1),
                            updatedAtMs = c.getLongOrDefault("updated_at", 0L),
                        )
                    )
                }
            }

            val status = when {
                !pluginInstalled || !paired -> BesConnectionStatus.SETUP_REQUIRED_IN_BES
                paused -> BesConnectionStatus.PAUSED
                else -> BesConnectionStatus.CONNECTED
            }

            BesDevicesSnapshot(
                status = status,
                devices = devices.sortedBy { it.percent },
                onlinePeerCount = onlineCount,
                sharingEnabled = sharingEnabled,
            )
        }.getOrElse { err ->
            if (err is SecurityException) {
                BesDevicesSnapshot(status = BesConnectionStatus.PERMISSION_REQUIRED)
            } else {
                BesDevicesSnapshot(status = BesConnectionStatus.SETUP_REQUIRED_IN_BES)
            }
        }
    }

    private fun Cursor.getStringOrEmpty(col: String): String {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getString(idx).orEmpty() else ""
    }

    private fun Cursor.getIntOrDefault(col: String, fallback: Int): Int {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else fallback
    }

    private fun Cursor.getLongOrDefault(col: String, fallback: Long): Long {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else fallback
    }

    companion object {
        const val PACKAGE_NAME = "com.deangelis.betterecosystemservices"
        const val AUTHORITY = "com.deangelis.betterecosystemservices.devices"
        const val METHOD_REFRESH = "refresh"
        const val PERMISSION_BES_DEVICES =
            "com.deangelis.betterecosystemservices.permission.ACCESS_CONNECTED_DEVICES"
    }
}
