package com.whatsgo2.app.data

import androidx.room.withTransaction
import com.whatsgo2.app.core.db.AppDatabase

class ContactRepository(private val db: AppDatabase) {
    suspend fun upsertNames(names: Collection<Pair<String, String>>) {
        if (names.isEmpty()) return
        db.withTransaction {
            names.forEach { (jid, name) ->
                if (jid.isNotBlank() && name.isNotBlank()) db.contactDao().upsertName(jid, name)
            }
        }
    }

    suspend fun insertPushNamesIfAbsent(names: Map<String, String>) {
        if (names.isEmpty()) return
        db.withTransaction {
            names.forEach { (jid, name) ->
                if (jid.isNotBlank() && name.isNotBlank()) db.contactDao().insertNameIfAbsent(jid, name)
            }
        }
    }
}
