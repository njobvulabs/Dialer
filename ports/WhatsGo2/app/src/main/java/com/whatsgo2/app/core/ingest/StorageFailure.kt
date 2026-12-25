package com.whatsgo2.app.core.ingest

import android.database.sqlite.SQLiteCantOpenDatabaseException
import android.database.sqlite.SQLiteDatabaseLockedException
import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteFullException
import android.database.sqlite.SQLiteReadOnlyDatabaseException
import android.database.sqlite.SQLiteTableLockedException
import java.io.IOException

/** Whether storage as a whole failed, as opposed to one item being unacceptable. */
internal fun isStorageFailure(error: Throwable): Boolean =
    generateSequence(error) { it.cause }.take(8).any {
        it is SQLiteFullException || it is SQLiteDiskIOException || it is SQLiteCantOpenDatabaseException ||
            it is SQLiteDatabaseLockedException || it is SQLiteTableLockedException ||
            it is SQLiteReadOnlyDatabaseException || it is IOException
    }
