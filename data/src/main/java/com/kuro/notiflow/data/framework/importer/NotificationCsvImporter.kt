package com.kuro.notiflow.data.framework.importer

import com.kuro.notiflow.domain.models.notifications.NotificationModel
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackReader
import java.nio.charset.StandardCharsets
import javax.inject.Inject

/**
 * A CSV parser and importer specifically for [NotificationModel] data.
 *
 * This class handles the manual parsing of CSV streams, including support for:
 * - RFC 4180 style quoted fields.
 * - Escape characters within quotes.
 * - Mapping CSV headers to domain models via [NotificationImportMapper].
 *
 * This is an injectable utility intended for use in the data layer.
 */
class NotificationCsvImporter @Inject constructor() : NotificationImporter {

    /**
     * Parses the provided [inputStream] into a list of [NotificationModel].
     *
     * @param inputStream The source stream containing CSV data.
     * @return A list of successfully parsed notification models. Returns an empty list
     *         if the file is empty or contains only a header.
     * @throws IllegalArgumentException If the file is detected as binary (contains null bytes)
     *         or if the CSV header is invalid/missing required columns.
     */
    override fun import(inputStream: InputStream): List<NotificationModel> {
        PushbackReader(
            BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)),
            1
        ).use { reader ->
            val header = readNextRow(reader) ?: return emptyList()
            val headerMap = NotificationImportMapper.headerMap(header)
            NotificationImportMapper.validateHeader(headerMap)

            val notifications = mutableListOf<NotificationModel>()
            while (true) {
                val row = readNextRow(reader) ?: break
                if (row.all { it.isBlank() }) continue
                notifications.add(NotificationImportMapper.toNotification(row, headerMap))
            }
            return notifications
        }
    }

    /**
     * Streams one CSV row at a time to handle quoted newlines/commas without loading
     * the entire file into memory as a single string.
     */
    private fun readNextRow(reader: PushbackReader): List<String>? {
        val row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var hasData = false

        while (true) {
            val code = reader.read()
            if (code == -1) {
                if (!hasData) return null
                row.add(cell.toString())
                return if (row.any { it.isNotEmpty() }) row else null
            }
            val c = code.toChar()
            if (c == '\u0000') {
                throw IllegalArgumentException("Binary file is not supported")
            }
            hasData = true
            when {
                c == '"' -> {
                    if (inQuotes) {
                        val next = reader.read()
                        if (next == '"'.code) {
                            cell.append('"')
                        } else {
                            if (next != -1) reader.unread(next)
                            inQuotes = false
                        }
                    } else {
                        inQuotes = true
                    }
                }
                c == ',' && !inQuotes -> {
                    row.add(cell.toString())
                    cell.setLength(0)
                }
                (c == '\n' || c == '\r') && !inQuotes -> {
                    if (c == '\r') {
                        val next = reader.read()
                        if (next != '\n'.code && next != -1) {
                            reader.unread(next)
                        }
                    }
                    row.add(cell.toString())
                    return row
                }
                else -> cell.append(c)
            }
        }
    }
}
