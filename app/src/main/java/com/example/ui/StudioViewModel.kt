package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.KadroApp
import com.example.data.AppScreen
import com.example.data.AspectRatioPreset
import com.example.data.AudioTrackConfig
import com.example.data.ColorGrade
import com.example.data.CompressConfig
import com.example.data.CompressMode
import com.example.data.CompressPreset
import com.example.data.CompressSourceInfo
import com.example.data.CompressUiState
import com.example.data.EditorTab
import com.example.data.EffectPreset
import com.example.data.ExportCodec
import com.example.data.ExportConfig
import com.example.data.ExportHistoryItem
import com.example.data.ExportUiState
import com.example.data.TextOverlayConfig
import com.example.data.TransitionType
import com.example.data.VideoClip
import com.example.data.VideoProject
import com.example.media.MediaMetadataHelper
import com.example.media.VideoExportEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@UnstableApi
class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as KadroApp).repository
    private val exportEngine = VideoExportEngine(application)

    private val _screen = MutableStateFlow<AppScreen>(AppScreen.Home)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _activeProject = MutableStateFlow<VideoProject?>(null)
    val activeProject: StateFlow<VideoProject?> = _activeProject.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _activeEditorTab = MutableStateFlow(EditorTab.CLIP)
    val activeEditorTab: StateFlow<EditorTab> = _activeEditorTab.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _thumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val thumbnails: StateFlow<Map<String, Bitmap>> = _thumbnails.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _previewExportItem = MutableStateFlow<ExportHistoryItem?>(null)
    val previewExportItem: StateFlow<ExportHistoryItem?> = _previewExportItem.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _compressSource = MutableStateFlow<CompressSourceInfo?>(null)
    val compressSource: StateFlow<CompressSourceInfo?> = _compressSource.asStateFlow()

    private val _compressConfig = MutableStateFlow(CompressConfig())
    val compressConfig: StateFlow<CompressConfig> = _compressConfig.asStateFlow()

    private val _compressState = MutableStateFlow<CompressUiState>(CompressUiState.Idle)
    val compressState: StateFlow<CompressUiState> = _compressState.asStateFlow()

    private var compressReturnScreen: AppScreen = AppScreen.Home

    private val undoStack = ArrayDeque<VideoProject>()
    private var autoSaveJob: Job? = null

    val savedProjects: StateFlow<List<VideoProject>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val exportHistory: StateFlow<List<ExportHistoryItem>> = repository.exports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun selectEditorTab(tab: EditorTab) {
        _activeEditorTab.value = tab
    }

    fun selectClip(clipId: String) {
        _selectedClipId.value = clipId
    }

    fun openExportPreview(item: ExportHistoryItem) {
        _previewExportItem.value = item
    }

    fun closeExportPreview() {
        _previewExportItem.value = null
    }

    fun startNewProjectFromUris(uris: List<Uri>, initialTab: EditorTab = EditorTab.CLIP) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImporting.value = true
            val context = getApplication<Application>()
            val newClips = uris.map { MediaMetadataHelper.inspectVideoClip(context, it) }
            val title = if (newClips.size > 1) {
                "ادغام ${newClips.size} ویدیو"
            } else {
                newClips.first().displayName
            }
            val project = VideoProject(
                title = title,
                clips = newClips
            )
            undoStack.clear()
            _canUndo.value = false
            _activeProject.value = project
            _selectedClipId.value = newClips.firstOrNull()?.id
            _activeEditorTab.value = initialTab
            _exportState.value = ExportUiState.Idle
            _screen.value = AppScreen.Editor
            _isImporting.value = false
            repository.saveProject(project)
            loadThumbnailsForClips(newClips)
        }
    }

    fun appendClipsFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val current = _activeProject.value ?: return
        viewModelScope.launch {
            _isImporting.value = true
            val context = getApplication<Application>()
            val added = uris.map { MediaMetadataHelper.inspectVideoClip(context, it) }
            pushUndo(current)
            val updated = current.copy(clips = current.clips + added)
            _activeProject.value = updated
            _selectedClipId.value = added.firstOrNull()?.id ?: _selectedClipId.value
            _isImporting.value = false
            scheduleSave(updated)
            loadThumbnailsForClips(added)
            showToast("${added.size} کلیپ به تایم‌لاین اضافه شد")
        }
    }

    fun openSavedProject(project: VideoProject) {
        undoStack.clear()
        _canUndo.value = false
        _activeProject.value = project
        _selectedClipId.value = project.clips.firstOrNull()?.id
        _activeEditorTab.value = EditorTab.CLIP
        _exportState.value = ExportUiState.Idle
        _screen.value = AppScreen.Editor
        loadThumbnailsForClips(project.clips)
    }

    fun deleteSavedProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            showToast("پروژه حذف شد")
        }
    }

    fun deleteExportItem(item: ExportHistoryItem) {
        viewModelScope.launch {
            runCatching { File(item.filePath).delete() }
            repository.deleteExport(item.id)
            showToast("فایل خروجی حذف شد")
        }
    }

    fun navigateToExport() {
        val project = _activeProject.value ?: return
        if (project.clips.isEmpty()) {
            showToast("حداقل یک کلیپ اضافه کنید")
            return
        }
        _exportState.value = ExportUiState.Idle
        _screen.value = AppScreen.Export
    }

    fun openCompressorMenu(fromScreen: AppScreen = AppScreen.Home, initialFileUri: Uri? = null) {
        compressReturnScreen = fromScreen
        _compressState.value = CompressUiState.Idle
        _screen.value = AppScreen.Compressor
        if (initialFileUri != null) {
            loadVideoForCompression(initialFileUri)
        }
    }

    fun loadVideoForCompression(uri: Uri) {
        viewModelScope.launch {
            _isImporting.value = true
            val context = getApplication<Application>()
            val info = MediaMetadataHelper.inspectVideoForCompression(context, uri)
            val suggestedTargetMb = (info.sizeMb * 0.45f).coerceAtLeast(1f)
            val suggestedMbps = ((info.sourceVideoBitrateBps / 1_000_000f) * 0.45f).coerceIn(0.3f, 20f)
            _compressSource.value = info
            _compressConfig.value = CompressConfig(
                mode = CompressMode.PRESET,
                preset = CompressPreset.TELEGRAM,
                crf = CompressPreset.TELEGRAM.crf,
                codec = if (info.isHevcSource) ExportCodec.H265 else ExportCodec.H264,
                targetSizeMb = ((suggestedTargetMb * 10f).toInt() / 10f).coerceAtLeast(0.5f),
                manualVideoMbps = ((suggestedMbps * 10f).toInt() / 10f).coerceAtLeast(0.25f)
            )
            _compressState.value = CompressUiState.Idle
            _isImporting.value = false
            val bmp = MediaMetadataHelper.loadThumbnail(context, info.uriString, maxSizePx = 320)
            if (bmp != null) {
                _thumbnails.update { it + (info.uriString to bmp) }
            }
        }
    }

    fun updateCompressConfig(config: CompressConfig) {
        _compressConfig.value = config
    }

    fun startCompression() {
        val source = _compressSource.value ?: return
        val config = _compressConfig.value
        val estimatedBytes = config.estimateOutputSizeBytes(source)
        _compressState.value = CompressUiState.Running(1, "شروع فشرده‌سازی ویدیو…", 0)
        exportEngine.startCompression(
            source = source,
            config = config,
            onProgress = { pct, stage, elapsed ->
                _compressState.value = CompressUiState.Running(pct, stage, elapsed)
            },
            onSuccess = { item, file ->
                viewModelScope.launch {
                    val savedUri = VideoExportEngine.saveVideoToGallery(
                        getApplication(),
                        file,
                        item.projectTitle
                    )
                    val finalized = item.copy(galleryUri = savedUri?.toString())
                    repository.recordExport(finalized)
                    _compressState.value = CompressUiState.Success(
                        item = finalized,
                        originalSizeBytes = source.fileSizeBytes,
                        estimatedSizeBytes = estimatedBytes,
                        savedToGallery = savedUri != null
                    )
                }
            },
            onError = { message ->
                _compressState.value = CompressUiState.Failed(message)
            }
        )
    }

    fun cancelCompression() {
        exportEngine.cancel()
        _compressState.value = CompressUiState.Idle
    }

    fun navigateBack(): Boolean {
        return when (_screen.value) {
            AppScreen.Compressor -> {
                if (_compressState.value is CompressUiState.Running) {
                    exportEngine.cancel()
                    _compressState.value = CompressUiState.Idle
                }
                _screen.value = compressReturnScreen
                true
            }
            AppScreen.Export -> {
                if (_exportState.value is ExportUiState.Running) {
                    exportEngine.cancel()
                    _exportState.value = ExportUiState.Idle
                }
                _screen.value = AppScreen.Editor
                true
            }
            AppScreen.Editor -> {
                _activeProject.value?.let { proj ->
                    viewModelScope.launch { repository.saveProject(proj) }
                }
                _screen.value = AppScreen.Home
                true
            }
            AppScreen.Home -> false
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeLast()
        _canUndo.value = undoStack.isNotEmpty()
        _activeProject.value = previous
        if (previous.clips.none { it.id == _selectedClipId.value }) {
            _selectedClipId.value = previous.clips.firstOrNull()?.id
        }
        scheduleSave(previous)
    }

    fun updateProjectTitle(title: String) {
        mutateProject(recordUndo = false) { it.copy(title = title) }
    }

    fun updateAspectRatio(aspect: AspectRatioPreset) {
        mutateProject { it.copy(aspectRatio = aspect) }
    }

    fun updateFillCrop(fillCrop: Boolean) {
        mutateProject { it.copy(fillCropFrame = fillCrop) }
    }

    fun updateTextOverlay(config: TextOverlayConfig) {
        mutateProject(recordUndo = false) { it.copy(textOverlay = config) }
    }

    fun setBackgroundAudio(uri: Uri) {
        val context = getApplication<Application>()
        MediaMetadataHelper.tryTakePersistablePermission(context, uri)
        val name = MediaMetadataHelper.queryDisplayName(context, uri, "موسیقی پس‌زمینه")
        mutateProject {
            it.copy(
                backgroundAudio = AudioTrackConfig(
                    uriString = uri.toString(),
                    displayName = name,
                    volume = 0.55f,
                    loop = true
                )
            )
        }
        showToast("موسیقی «$name» اضافه شد")
    }

    fun updateBackgroundAudio(transform: (AudioTrackConfig) -> AudioTrackConfig) {
        mutateProject(recordUndo = false) { proj ->
            val current = proj.backgroundAudio ?: return@mutateProject proj
            proj.copy(backgroundAudio = transform(current))
        }
    }

    fun removeBackgroundAudio() {
        mutateProject { it.copy(backgroundAudio = null) }
    }

    fun updateExportConfig(config: ExportConfig) {
        mutateProject(recordUndo = false) { it.copy(exportConfig = config) }
    }

    fun updateSelectedClip(recordUndo: Boolean = true, transform: (VideoClip) -> VideoClip) {
        val selId = _selectedClipId.value ?: return
        mutateProject(recordUndo = recordUndo) { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == selId) transform(it) else it })
        }
    }

    fun applyEffectToAllClips(preset: EffectPreset, intensity: Float) {
        mutateProject { proj ->
            proj.copy(
                clips = proj.clips.map {
                    it.copy(effectPreset = preset, effectIntensity = intensity)
                }
            )
        }
        showToast("افکت «${preset.titleFa}» روی همه کلیپ‌ها اعمال شد")
    }

    fun applyColorGradeToAllClips(grade: ColorGrade) {
        mutateProject { proj ->
            proj.copy(clips = proj.clips.map { it.copy(colorGrade = grade) })
        }
        showToast("تنظیمات رنگ روی همه کلیپ‌ها اعمال شد")
    }

    fun applyTransitionToAllCuts(type: TransitionType, durationMs: Long) {
        mutateProject { proj ->
            proj.copy(
                clips = proj.clips.mapIndexed { idx, clip ->
                    if (idx < proj.clips.lastIndex) {
                        clip.copy(transitionAfter = type, transitionDurationMs = durationMs)
                    } else {
                        clip.copy(transitionAfter = TransitionType.CUT)
                    }
                }
            )
        }
        showToast("ترنزیشن «${type.titleFa}» بین همه کلیپ‌ها تنظیم شد")
    }

    fun moveSelectedClip(delta: Int) {
        val proj = _activeProject.value ?: return
        val selId = _selectedClipId.value ?: return
        val idx = proj.clips.indexOfFirst { it.id == selId }
        val target = idx + delta
        if (idx < 0 || target !in proj.clips.indices) return
        val mutable = proj.clips.toMutableList()
        val item = mutable.removeAt(idx)
        mutable.add(target, item)
        mutateProject { it.copy(clips = mutable) }
    }

    fun duplicateSelectedClip() {
        val proj = _activeProject.value ?: return
        val selId = _selectedClipId.value ?: return
        val idx = proj.clips.indexOfFirst { it.id == selId }
        if (idx < 0) return
        val copy = proj.clips[idx].copy(id = UUID.randomUUID().toString())
        val mutable = proj.clips.toMutableList()
        mutable.add(idx + 1, copy)
        mutateProject { it.copy(clips = mutable) }
        _selectedClipId.value = copy.id
        loadThumbnailsForClips(listOf(copy))
        showToast("کپی کلیپ ساخته شد")
    }

    fun deleteSelectedClip() {
        val proj = _activeProject.value ?: return
        if (proj.clips.size <= 1) {
            showToast("پروژه باید حداقل یک کلیپ داشته باشد")
            return
        }
        val selId = _selectedClipId.value ?: return
        val remaining = proj.clips.filterNot { it.id == selId }
        mutateProject { it.copy(clips = remaining) }
        _selectedClipId.value = remaining.firstOrNull()?.id
    }

    fun cycleTransitionAfterClip(clipId: String) {
        val entries = TransitionType.entries
        mutateProject { proj ->
            proj.copy(
                clips = proj.clips.map { clip ->
                    if (clip.id == clipId) {
                        val next = entries[(entries.indexOf(clip.transitionAfter) + 1) % entries.size]
                        clip.copy(transitionAfter = next)
                    } else clip
                }
            )
        }
    }

    fun startExport(overrideConfig: ExportConfig? = null) {
        val project = _activeProject.value ?: return
        if (overrideConfig != null) {
            updateExportConfig(overrideConfig)
        }
        _exportState.value = ExportUiState.Running(1, "آماده‌سازی ادغام…")
        exportEngine.startExport(
            project = if (overrideConfig != null) project.copy(exportConfig = overrideConfig) else project,
            overrideConfig = overrideConfig,
            onProgress = { pct, stage ->
                _exportState.value = ExportUiState.Running(pct, stage)
            },
            onSuccess = { item, file, fastMerged ->
                viewModelScope.launch {
                    val savedUri = VideoExportEngine.saveVideoToGallery(
                        getApplication(),
                        file,
                        item.projectTitle
                    )
                    val finalized = item.copy(galleryUri = savedUri?.toString())
                    repository.recordExport(finalized)
                    _exportState.value = ExportUiState.Success(
                        item = finalized,
                        savedToGallery = savedUri != null,
                        fastMerged = fastMerged
                    )
                }
            },
            onError = { message ->
                _exportState.value = ExportUiState.Failed(message)
            }
        )
    }

    fun cancelExport() {
        exportEngine.cancel()
        _exportState.value = ExportUiState.Idle
    }

    fun saveExportItemToGallery(item: ExportHistoryItem) {
        viewModelScope.launch {
            val file = File(item.filePath)
            val uri = VideoExportEngine.saveVideoToGallery(getApplication(), file, item.projectTitle)
            if (uri != null) {
                val updated = item.copy(galleryUri = uri.toString())
                repository.recordExport(updated)
                val currentExp = _exportState.value
                if (currentExp is ExportUiState.Success) {
                    _exportState.value = currentExp.copy(item = updated, savedToGallery = true)
                }
                val currentComp = _compressState.value
                if (currentComp is CompressUiState.Success) {
                    _compressState.value = currentComp.copy(item = updated, savedToGallery = true)
                }
                showToast("در گالری (Movies/Kadro) ذخیره شد")
            } else {
                showToast("ذخیره در گالری ناموفق بود")
            }
        }
    }

    private fun pushUndo(snapshot: VideoProject) {
        if (undoStack.size >= 15) undoStack.removeFirst()
        undoStack.addLast(snapshot)
        _canUndo.value = true
    }

    private fun mutateProject(recordUndo: Boolean = true, transform: (VideoProject) -> VideoProject) {
        val current = _activeProject.value ?: return
        val next = transform(current).copy(updatedAtMs = System.currentTimeMillis())
        if (next == current) return
        if (recordUndo) pushUndo(current)
        _activeProject.value = next
        scheduleSave(next)
    }

    private fun scheduleSave(project: VideoProject) {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(450)
            repository.saveProject(project)
        }
    }

    fun loadThumbnailsForClips(clips: List<VideoClip>) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val currentMap = _thumbnails.value.toMutableMap()
            for (clip in clips) {
                if (!currentMap.containsKey(clip.uriString)) {
                    val bmp = MediaMetadataHelper.loadThumbnail(
                        context = context,
                        uriString = clip.uriString,
                        timeUs = (clip.trimStartMs * 1000L + 300_000L).coerceAtLeast(0L)
                    )
                    if (bmp != null) {
                        currentMap[clip.uriString] = bmp
                        _thumbnails.value = currentMap.toMap()
                    }
                }
            }
        }
    }

    override fun onCleared() {
        exportEngine.cancel()
        super.onCleared()
    }
}
