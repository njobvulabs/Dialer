package com.whatsgo2.app.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile WHERE id = 0 LIMIT 1")
    fun observe(): Flow<ProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(profile: ProfileEntity = ProfileEntity())

    @Query("UPDATE profile SET name = :name WHERE id = 0")
    suspend fun updateName(name: String)

    @Query("UPDATE profile SET about = :about WHERE id = 0")
    suspend fun updateAbout(about: String)

    @Query("UPDATE profile SET phone = :phone WHERE id = 0")
    suspend fun updatePhone(phone: String)

    @Query("UPDATE profile SET avatarUri = :avatarUri WHERE id = 0")
    suspend fun updateAvatar(avatarUri: String?)

    @Query("UPDATE profile SET username = :username WHERE id = 0")
    suspend fun updateUsername(username: String)
}
