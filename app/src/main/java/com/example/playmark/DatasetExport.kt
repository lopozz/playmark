package com.example.playmark

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.*

private const val EXPORT_FOLDER = "dataset-exports"

internal fun clearDatasetExports(cacheDir: File, all: Boolean = false) {
    // Recipients may read the ZIP after the chooser closes.
    val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
    File(cacheDir, EXPORT_FOLDER).listFiles().orEmpty().forEach {
        if (all || it.lastModified() < cutoff) it.delete()
    }
}

internal fun datasetShareIntent(context: Context, zip: File): Intent {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.dataset", zip)
    return Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, zip.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

internal fun writeDatasetZip(database: File, cacheDir: File): File {
    val folder = File(cacheDir, EXPORT_FOLDER).apply { mkdirs() }
    val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
    val archive = File.createTempFile("playmark_dataset_${stamp}_", ".zip", folder)
    try {
        ZipOutputStream(archive.outputStream().buffered()).use { zip ->
            SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.disableWriteAheadLogging()
                for (task in listOf("ideas", "chapters")) {
                    zip.putNextEntry(ZipEntry("$task.jsonl"))
                    val writer = zip.bufferedWriter(Charsets.UTF_8)
                    db.rawQuery("SELECT * FROM examples WHERE task = ? ORDER BY id", arrayOf(task)).use { rows ->
                        val names = rows.columnNames
                        while (rows.moveToNext()) {
                            writer.write(rows.toJson(names).toString())
                            writer.newLine()
                        }
                    }
                    writer.flush()
                    zip.closeEntry()
                }
            }
            // The store holds its write lock until both formats are complete.
            check(File(database.path + "-wal").length() == 0L)
            zip.putNextEntry(ZipEntry("examples.db"))
            database.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        return archive
    } catch (error: Exception) {
        archive.delete()
        throw error
    }
}

private fun Cursor.toJson(names: Array<String>) = buildJsonObject {
    names.forEachIndexed { index, name ->
        put(name, when (getType(index)) {
            Cursor.FIELD_TYPE_NULL -> JsonNull
            Cursor.FIELD_TYPE_INTEGER -> JsonPrimitive(getLong(index))
            Cursor.FIELD_TYPE_FLOAT -> JsonPrimitive(getDouble(index))
            else -> JsonPrimitive(getString(index))
        })
    }
}
