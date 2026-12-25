package io.github.wykopmobilny.ui.settings

import java.io.File

interface LogExporter {
    suspend fun buildExport(): File?
}
