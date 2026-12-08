package com.chlinux.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.root.RootManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootMountReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val root = RootManager.checkRootAccess()
                if (!root.granted) return@launch
                val distros = ChrootManager.loadInstalledDistros()
                for (distro in distros) {
                    if (distro.autoMountOnBoot) {
                        ChrootManager.mountAll(distro)
                    }
                }
            } catch (_: Throwable) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
