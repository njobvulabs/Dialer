package com.whatsgo2.app.data

import androidx.room.withTransaction
import com.whatsgo2.app.core.db.AppDatabase
import com.whatsgo2.app.core.db.StatusEntity
import java.io.File

/** A status that arrives again keeps what this phone already knows about it. */
internal fun StatusEntity.keepingLocalState(old: StatusEntity?): StatusEntity =
    if (old == null) this else copy(
        senderName = senderName.ifBlank { old.senderName },
        thumbnail = thumbnail.takeIf { it.isNotEmpty() } ?: old.thumbnail,
        localPath = localPath ?: old.localPath,
        viewed = viewed || old.viewed,
        isDeleted = isDeleted || old.isDeleted
    )

internal fun visibleStatuses(statuses: List<StatusEntity>, keepDeleted: Boolean): List<StatusEntity> =
    statuses.filter { keepDeleted || !it.isDeleted }

class StatusRepository(private val db: AppDatabase, filesDir: File) {
    private val mediaDir = File(filesDir, "media").canonicalFile

    suspend fun deleteExpired(now: Long = System.currentTimeMillis()) {
        val paths = db.withTransaction {
            val dao = db.statusDao()
            val paths = dao.expiredLocalPaths(now)
            dao.deleteExpiredViewers(now)
            dao.deleteExpiredReactions(now)
            dao.deleteExpired(now)
            paths
        }
        paths.forEach(::deleteOwnedFile)
    }

    suspend fun deleteLocal(status: StatusEntity) {
        db.withTransaction {
            db.statusDao().deleteViewers(status.id)
            db.reactionDao().deleteFor(listOf(status.id))
            db.statusDao().deleteById(status.id)
        }
        status.localPath?.let(::deleteOwnedFile)
    }

    private fun deleteOwnedFile(path: String) {
        val file = File(path).canonicalFile
        if (file.path.startsWith(mediaDir.path + File.separator)) file.delete()
    }
}
