package com.ducato.launcher.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/**
 * Receives native Android PackageInstaller.Session commit callbacks on Android 8-16.
 * Handles STATUS_PENDING_USER_ACTION by launching the system update confirmation dialog
 * and reports exact system diagnostics back to OtaUpdater.
 */
class OtaInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val rawMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val launched = runCatching {
                        context.startActivity(confirmIntent)
                    }.isSuccess
                    if (launched) {
                        OtaUpdater.reportPendingPrompt("Подтвердите установку в системном окне Android...")
                    } else {
                        // Android 14+ BAL fallback: foreground Settings screen launches it immediately
                        OtaUpdater.onPendingUserAction(confirmIntent)
                    }
                } else {
                    OtaUpdater.reportError("Система не передала окно подтверждения установки")
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                OtaUpdater.reportSuccess("Обновление успешно установлено!")
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                OtaUpdater.reportError("Установка отменена пользователем")
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                OtaUpdater.reportError(
                    "Конфликт подписи со старой версией. Удалите старый Ducato Launcher один раз и установите новый APK."
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                OtaUpdater.reportError("Недостаточно памяти на устройстве ($rawMsg)")
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                OtaUpdater.reportError("Повреждённый APK-файл ($rawMsg)")
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                OtaUpdater.reportError("Несовместимый пакет ($rawMsg)")
            }

            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                OtaUpdater.reportError("Установка заблокирована системой / Play Protect ($rawMsg)")
            }

            else -> {
                val detail = if (rawMsg.isNotBlank()) ": $rawMsg" else ""
                OtaUpdater.reportError("Ошибка установки Android (код $status)$detail")
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.ducato.launcher.ACTION_OTA_INSTALL_STATUS"
    }
}
