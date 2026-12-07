package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.model.MediaKind
import com.example.model.StickerDraft
import com.example.model.StickerItem
import com.example.model.StickerPack
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sticker_packs")
data class PackEntity(
    @PrimaryKey val id: String,
    val name: String,
    val author: String,
    val trayIconName: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "stickers")
data class StickerEntity(
    @PrimaryKey val id: String,
    val packId: String,
    val slotIndex: Int,
    val mediaKind: String,
    val sourceFileName: String,
    val renderedWebpName: String,
    val fileSizeBytes: Long,
    val isAnimated: Boolean,
    val durationMs: Int,
    val emojisCsv: String,
    val draftJson: String,
)

data class PackWithStickers(
    @Embedded val pack: PackEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "packId",
    )
    val stickers: List<StickerEntity>,
)

@Dao
interface StickerDao {
    @Transaction
    @Query("SELECT * FROM sticker_packs ORDER BY updatedAt DESC")
    fun observeAllPacks(): Flow<List<PackWithStickers>>

    @Transaction
    @Query("SELECT * FROM sticker_packs ORDER BY updatedAt DESC")
    suspend fun getAllPacksOnce(): List<PackWithStickers>

    @Transaction
    @Query("SELECT * FROM sticker_packs WHERE id = :packId")
    fun observePack(packId: String): Flow<PackWithStickers?>

    @Transaction
    @Query("SELECT * FROM sticker_packs WHERE id = :packId")
    suspend fun getPackOnce(packId: String): PackWithStickers?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPack(pack: PackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSticker(sticker: StickerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStickers(stickers: List<StickerEntity>)

    @Query("DELETE FROM stickers WHERE id = :stickerId")
    suspend fun deleteStickerById(stickerId: String)

    @Query("DELETE FROM stickers WHERE packId = :packId")
    suspend fun deleteStickersForPack(packId: String)

    @Query("DELETE FROM sticker_packs WHERE id = :packId")
    suspend fun deletePackById(packId: String)

    @Query("DELETE FROM stickers")
    suspend fun deleteAllStickers()

    @Query("DELETE FROM sticker_packs")
    suspend fun deleteAllPacks()
}

@Database(
    entities = [PackEntity::class, StickerEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun stickerDao(): StickerDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "moh_stikhaouse.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}

object StickerMappers {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val draftAdapter = moshi.adapter(StickerDraft::class.java)

    fun draftToJson(draft: StickerDraft): String = draftAdapter.toJson(draft)

    fun draftFromJson(json: String): StickerDraft =
        runCatching { draftAdapter.fromJson(json) }.getOrNull() ?: StickerDraft()

    fun PackWithStickers.toDomain(): StickerPack {
        val domainStickers = stickers
            .sortedBy { it.slotIndex }
            .map { entity ->
                StickerItem(
                    id = entity.id,
                    packId = entity.packId,
                    slotIndex = entity.slotIndex,
                    mediaKind = runCatching { MediaKind.valueOf(entity.mediaKind) }
                        .getOrDefault(MediaKind.IMAGE),
                    sourceFileName = entity.sourceFileName,
                    renderedWebpName = entity.renderedWebpName,
                    fileSizeBytes = entity.fileSizeBytes,
                    isAnimated = entity.isAnimated,
                    durationMs = entity.durationMs,
                    emojis = entity.emojisCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        .ifEmpty { listOf("😎", "🔥", "❤️") },
                    draft = draftFromJson(entity.draftJson),
                )
            }
        return StickerPack(
            id = pack.id,
            name = pack.name,
            author = pack.author,
            trayIconName = pack.trayIconName,
            createdAt = pack.createdAt,
            updatedAt = pack.updatedAt,
            stickers = domainStickers,
        )
    }

    fun StickerItem.toEntity(): StickerEntity = StickerEntity(
        id = id,
        packId = packId,
        slotIndex = slotIndex,
        mediaKind = mediaKind.name,
        sourceFileName = sourceFileName,
        renderedWebpName = renderedWebpName,
        fileSizeBytes = fileSizeBytes,
        isAnimated = isAnimated,
        durationMs = durationMs,
        emojisCsv = emojis.joinToString(","),
        draftJson = draftToJson(draft),
    )
}
