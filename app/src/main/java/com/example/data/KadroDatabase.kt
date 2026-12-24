package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val clipsJson: String,
    val metaJson: String,
    val totalDurationMs: Long,
    val clipCount: Int,
    val firstClipUri: String?,
    val updatedAtMs: Long
)

@Entity(tableName = "exports")
data class ExportEntity(
    @PrimaryKey val id: String,
    val projectTitle: String,
    val filePath: String,
    val galleryUri: String?,
    val resolutionLabel: String,
    val codecLabel: String,
    val fps: Int,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val createdAtMs: Long
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("SELECT * FROM exports ORDER BY createdAtMs DESC")
    fun observeExports(): Flow<List<ExportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExport(entity: ExportEntity)

    @Query("DELETE FROM exports WHERE id = :id")
    suspend fun deleteExportById(id: String)
}

@Database(entities = [ProjectEntity::class, ExportEntity::class], version = 1, exportSchema = false)
abstract class KadroDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        @Volatile
        private var instance: KadroDatabase? = null

        fun getInstance(context: Context): KadroDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KadroDatabase::class.java,
                    "kadro_studio.db"
                ).build().also { instance = it }
            }
        }
    }
}

class ProjectRepository(private val dao: ProjectDao) {

    val projects: Flow<List<VideoProject>> = dao.observeProjects().map { list ->
        list.map { entity ->
            val base = VideoProject(
                id = entity.id,
                title = entity.title,
                clips = JsonCodec.decodeClips(entity.clipsJson),
                updatedAtMs = entity.updatedAtMs
            )
            JsonCodec.applyMeta(base, entity.metaJson)
        }
    }

    val exports: Flow<List<ExportHistoryItem>> = dao.observeExports().map { list ->
        list.map { e ->
            ExportHistoryItem(
                id = e.id,
                projectTitle = e.projectTitle,
                filePath = e.filePath,
                galleryUri = e.galleryUri,
                resolutionLabel = e.resolutionLabel,
                codecLabel = e.codecLabel,
                fps = e.fps,
                durationMs = e.durationMs,
                fileSizeBytes = e.fileSizeBytes,
                createdAtMs = e.createdAtMs
            )
        }
    }

    suspend fun saveProject(project: VideoProject) {
        val now = System.currentTimeMillis()
        dao.upsertProject(
            ProjectEntity(
                id = project.id,
                title = project.title.ifBlank { "پروژه بدون نام" },
                clipsJson = JsonCodec.encodeClips(project.clips),
                metaJson = JsonCodec.encodeMeta(project),
                totalDurationMs = project.totalDurationMs,
                clipCount = project.clips.size,
                firstClipUri = project.clips.firstOrNull()?.uriString,
                updatedAtMs = now
            )
        )
    }

    suspend fun deleteProject(id: String) = dao.deleteProjectById(id)

    suspend fun recordExport(item: ExportHistoryItem) {
        dao.insertExport(
            ExportEntity(
                id = item.id,
                projectTitle = item.projectTitle,
                filePath = item.filePath,
                galleryUri = item.galleryUri,
                resolutionLabel = item.resolutionLabel,
                codecLabel = item.codecLabel,
                fps = item.fps,
                durationMs = item.durationMs,
                fileSizeBytes = item.fileSizeBytes,
                createdAtMs = item.createdAtMs
            )
        )
    }

    suspend fun deleteExport(id: String) = dao.deleteExportById(id)
}
