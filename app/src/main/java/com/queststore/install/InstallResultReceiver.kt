package com.queststore.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ApkInstaller.ACTION_RESULT) ApkInstaller.onResult(intent)
    }
}
