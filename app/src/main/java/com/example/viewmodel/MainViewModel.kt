package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.converter.ConversionEngine
import com.example.converter.VideoVisualConverter
import com.example.data.AppDatabase
import com.example.data.ConversionHistoryEntity
import com.example.data.PreferencesRepository
import com.example.data.UserPreferences
import com.example.model.ConversionOptions
import com.example.model.ConversionState
import com.example.model.HistoryFilter
import com.example.model.MediaCategory
import com.example.model.OutputFormat
import com.example.model.SelectedFileInfo
import com.example.ui.theme.ThemeMode
import com.example.util.FileUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class AppTab {
    CONVERT,
    HISTORY,
    SETTINGS
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val historyDao = AppDatabase.getInstance(appContext).conversionHistoryDao()
    private val prefsRepo = PreferencesRepository(appContext)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserPreferences()
    )

    private val _currentTab = MutableStateFlow(AppTab.CONVERT)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _selectedFile = MutableStateFlow<SelectedFileInfo?>(null)
    val selectedFile: StateFlow<SelectedFileInfo?> = _selectedFile.asStateFlow()

    private val _pendingFileForSheet = MutableStateFlow<SelectedFileInfo?>(null)
    val pendingFileForSheet: StateFlow<SelectedFileInfo?> = _pendingFileForSheet.asStateFlow()

    private val _pendingFormatsForSheet = MutableStateFlow<List<OutputFormat>>(emptyList())
    val pendingFormatsForSheet: StateFlow<List<OutputFormat>> = _pendingFormatsForSheet.asStateFlow()

    private val _availableFormats = MutableStateFlow<List<OutputFormat>>(emptyList())
    val availableFormats: StateFlow<List<OutputFormat>> = _availableFormats.asStateFlow()

    private val _targetFormat = MutableStateFlow(OutputFormat.MP3)
    val targetFormat: StateFlow<OutputFormat> = _targetFormat.asStateFlow()

    private val _options = MutableStateFlow(ConversionOptions())
    val options: StateFlow<ConversionOptions> = _options.asStateFlow()

    private val _conversionState = MutableStateFlow<ConversionState>(ConversionState.Idle)
    val conversionState: StateFlow<ConversionState> = _conversionState.asStateFlow()

    private val _videoPreviewFrame = MutableStateFlow<Bitmap?>(null)
    val videoPreviewFrame: StateFlow<Bitmap?> = _videoPreviewFrame.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    private val _historySearch = MutableStateFlow("")
    val historySearch: StateFlow<String> = _historySearch.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val allHistory: StateFlow<List<ConversionHistoryEntity>> = historyDao.observeAll().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val filteredHistory: StateFlow<List<ConversionHistoryEntity>> = combine(
        allHistory,
        _historyFilter,
        _historySearch
    ) { list, filter, query ->
        val q = query.trim().lowercase()
        list.filter { item ->
            val matchCat = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.VIDEO -> item.category == MediaCategory.VIDEO.name
                HistoryFilter.IMAGE -> item.category == MediaCategory.IMAGE.name
                HistoryFilter.AUDIO -> item.category == MediaCategory.AUDIO.name
            }
            val matchQuery = q.isEmpty() ||
                item.outputName.lowercase().contains(q) ||
                item.sourceName.lowercase().contains(q) ||
                item.sourceExtension.lowercase().contains(q) ||
                item.targetExtension.lowercase().contains(q)
            matchCat && matchQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var conversionJob: Job? = null
    private var previewJob: Job? = null

    init {
        refreshCacheSize()
    }

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun toggleQuickTheme(isCurrentlyDark: Boolean) {
        val next = if (isCurrentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
        viewModelScope.launch { prefsRepo.setThemeMode(next) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setDefaultImageQuality(quality: Int) {
        viewModelScope.launch { prefsRepo.setDefaultImageQuality(quality) }
    }

    fun setDefaultMp3Bitrate(bitrate: Int) {
        viewModelScope.launch { prefsRepo.setDefaultMp3Bitrate(bitrate) }
    }

    fun setAutoSave(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoSave(enabled) }
    }

    fun setQuickNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setQuickNotificationEnabled(enabled) }
    }

    fun setHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun setHistorySearch(query: String) {
        _historySearch.value = query
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun handlePickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                FileUtils.inspectUris(appContext, uris)
            }
            if (info == null) {
                _snackbarMessage.value = "Không thể đọc tệp đã chọn."
                return@launch
            }
            val formats = OutputFormat.forSource(info.category, info.extension, info.isMultiImage)
            _pendingFileForSheet.value = info
            _pendingFormatsForSheet.value = formats
        }
    }

    fun confirmSheetFormat(chosen: OutputFormat) {
        val info = _pendingFileForSheet.value ?: return
        val formats = _pendingFormatsForSheet.value
        val prefs = preferences.value
        val defaultEndMs = if (info.durationMs > 0L) {
            minOf(info.durationMs, 5000L)
        } else 5000L

        _pendingFileForSheet.value = null
        _pendingFormatsForSheet.value = emptyList()
        _conversionState.value = ConversionState.Idle
        _selectedFile.value = info
        _availableFormats.value = formats
        _targetFormat.value = chosen
        _options.value = ConversionOptions(
            outputName = if (info.isMultiImage) "monoconvert_${System.currentTimeMillis() % 10000}" else info.baseName,
            audioBitrateKbps = prefs.defaultMp3Bitrate,
            imageQuality = prefs.defaultImageQuality,
            gifStartMs = 0L,
            gifEndMs = defaultEndMs,
            frameTimestampMs = 0L
        )
        _currentTab.value = AppTab.CONVERT

        if (info.category == MediaCategory.VIDEO) {
            loadVideoPreviewFrame(info.primaryUri, 0L)
        } else {
            _videoPreviewFrame.value = null
        }
    }

    fun dismissFormatSheet() {
        _pendingFileForSheet.value = null
        _pendingFormatsForSheet.value = emptyList()
    }

    fun loadVideoPreviewFrame(uri: Uri, timestampMs: Long) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch(Dispatchers.IO) {
            val bmp = VideoVisualConverter.loadFrameAt(appContext, uri, timestampMs, maxWidth = 640)
            _videoPreviewFrame.value = bmp
        }
    }

    fun selectTargetFormat(format: OutputFormat) {
        _targetFormat.value = format
    }

    fun updateOptions(transform: (ConversionOptions) -> ConversionOptions) {
        _options.value = transform(_options.value)
    }

    fun closeStudio() {
        cancelConversion()
        _selectedFile.value = null
        _conversionState.value = ConversionState.Idle
        _videoPreviewFrame.value = null
    }

    fun resetConversionState() {
        _conversionState.value = ConversionState.Idle
    }

    fun startConversion() {
        val file = _selectedFile.value ?: return
        val format = _targetFormat.value
        val currentOptions = _options.value
        val autoSave = preferences.value.autoSaveToDevice

        conversionJob?.cancel()
        _conversionState.value = ConversionState.Running(0f, "Đang chuẩn bị…")

        conversionJob = viewModelScope.launch {
            val outDir = FileUtils.getConvertedDir(appContext)
            val cleanBase = FileUtils.sanitizeFileName(currentOptions.outputName, file.baseName)
            val finalFileName = "$cleanBase.${format.extension}"
            var outputFile = File(outDir, finalFileName)
            if (outputFile.exists()) {
                outputFile = File(outDir, "${cleanBase}_${System.currentTimeMillis() % 10000}.${format.extension}")
            }

            try {
                withContext(Dispatchers.IO) {
                    ConversionEngine.execute(
                        context = appContext,
                        file = file,
                        targetFormat = format,
                        options = currentOptions,
                        outputFile = outputFile,
                        onProgress = { progress, message ->
                            _conversionState.value = ConversionState.Running(progress, message)
                        }
                    )
                }

                val outSize = outputFile.length()
                val publicUri = if (autoSave) {
                    withContext(Dispatchers.IO) {
                        FileUtils.saveToPublicStorage(appContext, outputFile, outputFile.name, format)
                    }
                } else null

                val historyEntity = ConversionHistoryEntity(
                    outputName = outputFile.name,
                    outputPath = outputFile.absolutePath,
                    sourceName = file.displayName,
                    sourceExtension = file.extension.uppercase(),
                    targetExtension = format.label,
                    category = file.category.name,
                    sourceSizeBytes = file.sizeBytes,
                    outputSizeBytes = outSize,
                    savedPublicUri = publicUri
                )
                val id = historyDao.insert(historyEntity)
                refreshCacheSize()

                _conversionState.value = ConversionState.Success(
                    historyId = id,
                    outputPath = outputFile.absolutePath,
                    outputName = outputFile.name,
                    sourceExtension = file.extension.uppercase(),
                    targetFormat = format,
                    sourceSizeBytes = file.sizeBytes,
                    outputSizeBytes = outSize,
                    savedPublicUri = publicUri
                )
            } catch (_: CancellationException) {
                outputFile.delete()
                _conversionState.value = ConversionState.Idle
                _snackbarMessage.value = "Đã hủy chuyển đổi"
            } catch (e: Exception) {
                outputFile.delete()
                _conversionState.value = ConversionState.Error(
                    e.message ?: "Đã xảy ra lỗi khi chuyển đổi tệp."
                )
            }
        }
    }

    fun cancelConversion() {
        conversionJob?.cancel()
        conversionJob = null
    }

    fun saveResultToPublicStorage(success: ConversionState.Success) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                FileUtils.saveToPublicStorage(
                    appContext, File(success.outputPath), success.outputName, success.targetFormat
                )
            }
            if (uri != null) {
                historyDao.updatePublicUri(success.historyId, uri)
                _conversionState.value = success.copy(savedPublicUri = uri)
                _snackbarMessage.value = "Đã lưu vào thư mục covert trên máy"
            } else {
                _snackbarMessage.value = "Không thể lưu tự động — hãy dùng nút Chia sẻ"
            }
        }
    }

    fun saveResultToUri(filePath: String, destUri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                FileUtils.copyFileToUri(appContext, File(filePath), destUri)
            }
            _snackbarMessage.value = if (ok) "Đã lưu tệp thành công" else "Lưu tệp thất bại"
        }
    }

    fun deleteHistoryItem(item: ConversionHistoryEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { File(item.outputPath).delete() }
            }
            historyDao.deleteById(item.id)
            refreshCacheSize()
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                FileUtils.getConvertedDir(appContext).listFiles()?.forEach { it.delete() }
            }
            historyDao.deleteAll()
            refreshCacheSize()
            _snackbarMessage.value = "Đã xóa toàn bộ lịch sử"
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                appContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            }
            refreshCacheSize()
            _snackbarMessage.value = "Đã dọn sạch bộ nhớ tạm"
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val size = FileUtils.calculateFolderSize(FileUtils.getConvertedDir(appContext)) +
                FileUtils.calculateFolderSize(appContext.cacheDir)
            _cacheSizeBytes.value = size
        }
    }
}
