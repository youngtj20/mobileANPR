package com.platescan.anpr.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.platescan.anpr.data.ScanRecord
import java.io.File

/** Shares a saved scan (photo + readout text) through the Android share sheet. */
fun shareScan(context: Context, record: ScanRecord) {
    val photo = record.photoFile?.takeIf { it.exists() }
    val summary = buildString {
        append(record.plate)
        if (record.countryName.isNotBlank()) {
            append(" · ").append(record.countryName)
        }
        if (record.confidence > 0) {
            append(" · ").append(record.confidence).append("% confidence")
        }
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = if (photo != null) "image/jpeg" else "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "PlateScan read ${record.plate}")
        putExtra(Intent.EXTRA_TEXT, "$summary\nCaptured with PlateScan ANPR (on-device).")
        if (photo != null) {
            val uri = runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photo)
            }.getOrNull()
            if (uri != null) {
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("scan", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
    runCatching { context.startActivity(Intent.createChooser(send, "Share scan")) }
}

/** Shares the exported CSV file through the Android share sheet. */
fun shareCsv(context: Context, file: File) {
    if (!file.exists()) return
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull() ?: return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_SUBJECT, "PlateScan scan log export")
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("scan log", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(send, "Export scan log")) }
}
