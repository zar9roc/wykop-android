package io.github.wykopmobilny.initializers

import android.content.Context
import android.os.Build
import io.github.wykopmobilny.BuildConfig
import io.github.wykopmobilny.kotlin.LogExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object LogExport {
    private const val MAX_EXPORT_BYTES = 2L * 1024 * 1024

    suspend fun build(
        context: Context,
        preferences: () -> List<Pair<String, String>>,
        extraSettings: () -> List<String>,
    ): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                val app = context.applicationContext
                val now = Date()
                val dir = app.cacheDir.resolve("logs").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(now)
                val output = dir.resolve("wykop-logs-$stamp.txt")
                val logDir = (app.getExternalFilesDir(null) ?: app.filesDir).resolve("crashlogs")
                val header =
                    listOf(
                        "app ${BuildConfig.VERSION_NAME}.${BuildConfig.BUILD_COUNTER}",
                        "versionCode ${BuildConfig.VERSION_CODE}",
                        "buildType ${BuildConfig.BUILD_TYPE}",
                        "applicationId ${BuildConfig.APPLICATION_ID}",
                        "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
                        "device ${Build.MANUFACTURER} ${Build.MODEL}",
                        "exported ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(now)} ${TimeZone.getDefault().id}",
                    )
                val settings =
                    runCatching { LogExportFormat.settingLines(preferences()) + extraSettings() }
                        .getOrElse { listOf("(blad odczytu ustawien: ${it.javaClass.simpleName})") }
                val preamble =
                    buildString {
                        header.forEach { append(it).append('\n') }
                        append("\n===== Ustawienia =====\n")
                        settings.forEach { append(it).append('\n') }
                        append('\n')
                    }
                output.bufferedWriter().use { out ->
                    out.write(preamble)
                    val budget = MAX_EXPORT_BYTES - preamble.toByteArray().size
                    LogExportFormat.writeLogs(out, listOf(logDir.resolve("log.1.txt"), logDir.resolve("log.txt")), budget)
                }
                output
            }.getOrNull()
        }
}
