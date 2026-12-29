package com.example.playmark

import android.os.Build

/** One line that says which phone this is, for the reports: maker and model, Android version, processor type, cores. */
fun deviceSummary(): String {
    return "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, " +
        "${Build.SUPPORTED_ABIS.first()}, ${Runtime.getRuntime().availableProcessors()} cores"
}
