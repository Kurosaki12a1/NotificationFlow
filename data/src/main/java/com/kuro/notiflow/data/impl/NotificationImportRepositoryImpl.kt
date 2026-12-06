package com.kuro.notiflow.data.impl

import com.kuro.notiflow.data.framework.importer.ImportFileReader
import com.kuro.notiflow.data.framework.importer.NotificationImporter
import com.kuro.notiflow.domain.api.importer.NotificationImportRepository
import com.kuro.notiflow.domain.models.notifications.NotificationModel
import com.kuro.notiflow.domain.utils.AppLog
import com.kuro.notiflow.domain.utils.wrap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.poifs.filesystem.FileMagic
import javax.inject.Inject

class NotificationImportRepositoryImpl @Inject constructor(
    private val csvImporter: NotificationImporter,
    private val excelImporter: NotificationImporter,
    private val fileReader: ImportFileReader
) : NotificationImportRepository {
    override suspend fun importNotifications(uriString: String): Result<List<NotificationModel>> =
        withContext(Dispatchers.IO) {
            wrap {
                AppLog.i(TAG, "importNotifications uri=$uriString")
                fileReader.openInputStream(uriString)?.use { rawInput ->
                    val bufferedInput = FileMagic.prepareToCheckMagic(rawInput)
                    bufferedInput.mark(1)
                    val firstByte = bufferedInput.read()
                    if (firstByte == -1) return@wrap emptyList()
                    bufferedInput.reset()

                    val magic = FileMagic.valueOf(bufferedInput)
                    when (magic) {
                        FileMagic.OLE2, FileMagic.OOXML ->
                            excelImporter.import(bufferedInput)
                        else -> csvImporter.import(bufferedInput)
                    }
                } ?: error("Failed to open import input stream")
            }
        }

    companion object {
        private const val TAG = "NotificationImportRepositoryImpl"
    }
}
