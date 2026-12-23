package dev.scqffold.mcperf.log

import java.io.BufferedWriter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

internal object Csv {
    /**
     * Adds [row] to [file], which is created with [columns] as its first line if needed. A file from an older
     * version with other columns is kept under a new name.
     */
    fun append(file: Path, columns: List<String>, row: List<String>) {
        Files.createDirectories(file.parent)
        val header = columns.joinToString(",", transform = ::escape)
        if (Files.exists(file) && Files.newBufferedReader(file).use { it.readLine() } != header) {
            val oldName = "${file.fileName.toString().removeSuffix(".csv")}-old-${System.currentTimeMillis()}.csv"
            Files.move(file, file.resolveSibling(oldName))
        }
        val isNew = Files.notExists(file)
        Files.newBufferedWriter(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND).use {
            if (isNew) writeRow(it, columns)
            writeRow(it, row)
        }
    }

    fun writeRow(target: BufferedWriter, values: List<String>) {
        target.write(values.joinToString(",", transform = ::escape))
        target.newLine()
    }

    private fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${value.replace("\"", "\"\"")}\"" else value
}
