package rs.rajofearth.galery.explore

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rs.rajofearth.galery.data.GaleryPreferences
import rs.rajofearth.galery.data.MediaItem

sealed interface ExploreSetupPhase {
    data object Off : ExploreSetupPhase
    data class Downloading(val bytes: Long, val total: Long) : ExploreSetupPhase
    data object Verifying : ExploreSetupPhase
    data object Active : ExploreSetupPhase
    data class Failed(val reason: String) : ExploreSetupPhase
}

data class ExploreUiState(
    val enabled: Boolean = false,
    val setupPhase: ExploreSetupPhase = ExploreSetupPhase.Off,
    val indexing: Boolean = false,
    val indexedCount: Int = 0,
    val totalCount: Int = 0,
    val peopleClusters: List<ExplorePeopleGroup> = emptyList(),
    val placeGroups: List<ExplorePlaceGroup> = emptyList(),
    val categoryGroups: List<ExploreCategoryGroup> = emptyList(),
    val storageBytes: Long = 0L,
    val hasLocationPermission: Boolean = true,
)

class ExploreController(
    context: Context,
    private val prefs: GaleryPreferences = GaleryPreferences(context),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    private val appContext = context.applicationContext
    private val packManager = ExplorePackManager(appContext)
    private var database: ExploreDatabase? = null
    private var setupJob: Job? = null
    private var indexJob: Job? = null

    @Volatile
    private var latestItems: List<MediaItem> = emptyList()

    private val _uiState = MutableStateFlow(
        ExploreUiState(
            enabled = prefs.exploreEnabled,
            setupPhase = if (prefs.exploreEnabled) ExploreSetupPhase.Active else ExploreSetupPhase.Off,
            indexedCount = prefs.exploreIndexedCount,
            hasLocationPermission = hasMediaLocationPermission(appContext),
        ),
    )
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    val isEnabled: Boolean get() = _uiState.value.enabled

    fun estimateDownloadBytes(): Long = packManager.estimateDownloadBytes()

    fun estimateIndexBytes(mediaCount: Int): Long = packManager.estimateIndexBytes(mediaCount)

    fun refreshLocationPermission() {
        val granted = hasMediaLocationPermission(appContext)
        _uiState.update { it.copy(hasLocationPermission = granted) }
    }

    fun refreshStorage() {
        scope.launch(Dispatchers.IO) {
            val bytes = packManager.storageUsedBytes()
            _uiState.update { it.copy(storageBytes = bytes) }
        }
    }

    fun enableAndSetup(items: List<MediaItem> = latestItems) {
        if (items.isNotEmpty()) latestItems = items
        if (setupJob?.isActive == true) return
        indexJob?.cancel()
        indexJob = null

        val estimatedTotal = packManager.estimateDownloadBytes()
        _uiState.update {
            it.copy(
                setupPhase = ExploreSetupPhase.Downloading(0L, estimatedTotal),
                hasLocationPermission = hasMediaLocationPermission(appContext),
            )
        }

        setupJob = scope.launch {
            try {
                val version = packManager.downloadAndInstallPack(
                    onProgress = { received, total ->
                        _uiState.update {
                            it.copy(setupPhase = ExploreSetupPhase.Downloading(received, total))
                        }
                    },
                    onVerifying = {
                        _uiState.update { it.copy(setupPhase = ExploreSetupPhase.Verifying) }
                    },
                )
                prefs.explorePackVersion = version
                prefs.exploreEnabled = true
                val snapshot = withContext(Dispatchers.IO) {
                    requireDatabase().loadSnapshot()
                }
                val usedBytes = withContext(Dispatchers.IO) { packManager.storageUsedBytes() }
                _uiState.update {
                    it.copy(
                        enabled = true,
                        setupPhase = ExploreSetupPhase.Active,
                        indexedCount = snapshot.indexedCount,
                        totalCount = latestItems.size,
                        peopleClusters = snapshot.peopleGroups,
                        placeGroups = snapshot.placeGroups,
                        categoryGroups = snapshot.categoryGroups,
                        storageBytes = usedBytes,
                    )
                }
                if (latestItems.isNotEmpty()) {
                    syncLibrary(latestItems)
                }
            } catch (e: CancellationException) {
                _uiState.update {
                    it.copy(
                        enabled = prefs.exploreEnabled,
                        setupPhase = if (prefs.exploreEnabled) ExploreSetupPhase.Active else ExploreSetupPhase.Off,
                    )
                }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        enabled = false,
                        setupPhase = ExploreSetupPhase.Failed(e.message.orEmpty()),
                    )
                }
            } finally {
                setupJob = null
            }
        }
    }

    fun cancelSetup() {
        setupJob?.cancel()
        setupJob = null
        _uiState.update {
            it.copy(
                enabled = prefs.exploreEnabled,
                setupPhase = if (prefs.exploreEnabled) ExploreSetupPhase.Active else ExploreSetupPhase.Off,
            )
        }
    }

    fun disable() {
        setupJob?.cancel()
        setupJob = null
        indexJob?.cancel()
        indexJob = null
        prefs.exploreEnabled = false
        _uiState.update {
            it.copy(
                enabled = false,
                setupPhase = ExploreSetupPhase.Off,
                indexing = false,
            )
        }
    }

    fun cleanupAll() {
        setupJob?.cancel()
        setupJob = null
        indexJob?.cancel()
        indexJob = null
        prefs.exploreEnabled = false
        prefs.explorePackVersion = 0
        prefs.exploreIndexedCount = 0

        _uiState.update {
            ExploreUiState(
                enabled = false,
                setupPhase = ExploreSetupPhase.Off,
                indexing = false,
                indexedCount = 0,
                totalCount = latestItems.size,
                storageBytes = 0L,
                hasLocationPermission = hasMediaLocationPermission(appContext),
            )
        }

        scope.launch(Dispatchers.IO) {
            closeDatabase()
            ExploreDatabase.deleteDatabase(appContext)
            packManager.deleteAllResources()
            val remaining = packManager.storageUsedBytes()
            _uiState.update { it.copy(storageBytes = remaining) }
        }
    }

    fun rescanNow() {
        if (!prefs.exploreEnabled) return
        syncLibrary(latestItems, forceRescan = true)
    }

    fun syncLibrary(items: List<MediaItem>, forceRescan: Boolean = false) {
        latestItems = items
        if (!prefs.exploreEnabled) {
            _uiState.update { it.copy(totalCount = items.size) }
            return
        }

        indexJob?.cancel()
        indexJob = scope.launch(Dispatchers.Default) {
            try {
                val db = requireDatabase()
                val validKeys = items.mapTo(HashSet(items.size)) { it.key }
                val pruned = withContext(Dispatchers.IO) { db.pruneRemoved(validKeys) }
                val existing = withContext(Dispatchers.IO) { db.indexedSignatures() }
                val pending = if (forceRescan) {
                    items
                } else {
                    items.filter { item ->
                        val sig = existing[item.key]
                        sig == null || sig.dateModified != item.dateAdded || sig.sizeBytes != item.sizeBytes
                    }
                }

                val initialSnapshot = withContext(Dispatchers.IO) {
                    if (pruned > 0) db.recomputeFaceClusters()
                    db.loadSnapshot()
                }
                val initialBytes = withContext(Dispatchers.IO) { packManager.storageUsedBytes() }
                prefs.exploreIndexedCount = initialSnapshot.indexedCount
                _uiState.update {
                    it.copy(
                        enabled = true,
                        setupPhase = ExploreSetupPhase.Active,
                        indexing = pending.isNotEmpty(),
                        indexedCount = initialSnapshot.indexedCount,
                        totalCount = items.size,
                        peopleClusters = initialSnapshot.peopleGroups,
                        placeGroups = initialSnapshot.placeGroups,
                        categoryGroups = initialSnapshot.categoryGroups,
                        storageBytes = initialBytes,
                        hasLocationPermission = hasMediaLocationPermission(appContext),
                    )
                }
                if (pending.isEmpty()) return@launch

                val gazetteer = withContext(Dispatchers.IO) { packManager.loadGazetteer() }
                val lexicon = withContext(Dispatchers.IO) { packManager.loadLexicon() }
                val allowLocation = hasMediaLocationPermission(appContext)
                val workerDispatcher = Dispatchers.IO.limitedParallelism(ANALYSIS_PARALLELISM)

                for (chunk in pending.chunked(INDEX_BATCH_SIZE)) {
                    ensureActive()
                    val rows = coroutineScope {
                        chunk.map { item ->
                            async(workerDispatcher) {
                                ensureActive()
                                analyzeItem(item, gazetteer, lexicon, allowLocation)
                            }
                        }.awaitAll()
                    }.filterNotNull()
                    ensureActive()
                    withContext(Dispatchers.IO) { db.upsertItems(rows) }
                    val currentCount = withContext(Dispatchers.IO) { db.indexedCount() }
                    _uiState.update {
                        it.copy(
                            indexing = true,
                            indexedCount = currentCount,
                            totalCount = items.size,
                        )
                    }
                }

                ensureActive()
                val finalSnapshot = withContext(Dispatchers.IO) {
                    db.recomputeFaceClusters()
                    db.loadSnapshot()
                }
                val finalBytes = withContext(Dispatchers.IO) { packManager.storageUsedBytes() }
                prefs.exploreIndexedCount = finalSnapshot.indexedCount
                _uiState.update {
                    it.copy(
                        indexing = false,
                        indexedCount = finalSnapshot.indexedCount,
                        totalCount = items.size,
                        peopleClusters = finalSnapshot.peopleGroups,
                        placeGroups = finalSnapshot.placeGroups,
                        categoryGroups = finalSnapshot.categoryGroups,
                        storageBytes = finalBytes,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(indexing = false) }
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(indexing = false) }
            }
        }
    }

    suspend fun searchOffline(query: String, items: List<MediaItem>): List<MediaItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || !prefs.exploreEnabled) return emptyList()
        val matchedKeys = withContext(Dispatchers.IO) {
            requireDatabase().searchText(trimmed)
        }
        if (matchedKeys.isEmpty()) return emptyList()
        return items.filter { it.key in matchedKeys }
    }

    fun close() {
        setupJob?.cancel()
        indexJob?.cancel()
        closeDatabase()
    }

    private fun analyzeItem(
        item: MediaItem,
        gazetteer: List<GazetteerEntry>,
        lexicon: Set<String>,
        allowLocation: Boolean,
    ): IndexedMediaRow? {
        return try {
            if (item.isVideo) {
                val categories = OnDeviceCategoryClassifier.classify(
                    ImageSignals(
                        isVideo = true,
                        displayName = item.displayName,
                        relativePath = item.relativePath,
                        width = item.width,
                        height = item.height,
                    ),
                )
                val text = OnDeviceTextIndexer.extractTextTokens(
                    displayName = item.displayName,
                    relativePath = item.relativePath,
                    exifMetadata = null,
                    lexicon = lexicon,
                )
                IndexedMediaRow(
                    mediaKey = item.key,
                    dateModified = item.dateAdded,
                    sizeBytes = item.sizeBytes,
                    faceDescriptors = emptyList(),
                    place = null,
                    categories = categories,
                    searchableText = text,
                )
            } else {
                val exif = readItemExif(item, allowLocation)
                val bitmap = decodeAnalysisBitmap(item)
                try {
                    val faces = if (bitmap != null) OnDeviceFaceIndexer.detectAndDescribe(bitmap) else emptyList()
                    val stats = if (bitmap != null) OnDeviceCategoryClassifier.computePixelStats(bitmap) else null
                    val categories = OnDeviceCategoryClassifier.classify(
                        ImageSignals(
                            isVideo = false,
                            displayName = item.displayName,
                            relativePath = item.relativePath,
                            width = item.width.takeIf { it > 0 } ?: (bitmap?.width ?: 0),
                            height = item.height.takeIf { it > 0 } ?: (bitmap?.height ?: 0),
                            faceCount = faces.size,
                            stats = stats,
                        ),
                    )
                    val place = exif.gps?.let { point ->
                        val cellKey = placeCellKey(point.lat, point.lon)
                        MediaPlaceRecord(
                            cellKey = cellKey,
                            label = resolvePlaceLabel(cellKey, point.lat, point.lon, gazetteer),
                            lat = point.lat,
                            lon = point.lon,
                        )
                    }
                    val searchableText = OnDeviceTextIndexer.extractSearchableText(
                        bitmap = bitmap,
                        displayName = item.displayName,
                        relativePath = item.relativePath,
                        exifMetadata = exif,
                        lexicon = lexicon,
                    )
                    IndexedMediaRow(
                        mediaKey = item.key,
                        dateModified = item.dateAdded,
                        sizeBytes = item.sizeBytes,
                        faceDescriptors = faces,
                        place = place,
                        categories = categories,
                        searchableText = searchableText,
                    )
                } finally {
                    if (bitmap != null && !bitmap.isRecycled) {
                        bitmap.recycle()
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readItemExif(item: MediaItem, allowLocation: Boolean): ExifMetadata {
        val resolver = appContext.contentResolver
        val targetUri = if (allowLocation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                MediaStore.setRequireOriginal(item.contentUri)
            } catch (_: UnsupportedOperationException) {
                item.contentUri
            }
        } else {
            item.contentUri
        }
        return try {
            resolver.openInputStream(targetUri)?.use(::readExifMetadata) ?: ExifMetadata()
        } catch (_: SecurityException) {
            try {
                resolver.openInputStream(item.contentUri)?.use(::readExifMetadata) ?: ExifMetadata()
            } catch (_: Exception) {
                ExifMetadata()
            }
        } catch (_: IOException) {
            ExifMetadata()
        } catch (_: IllegalArgumentException) {
            ExifMetadata()
        }
    }

    private fun decodeAnalysisBitmap(item: MediaItem): Bitmap? {
        val resolver = appContext.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val thumb = resolver.loadThumbnail(item.contentUri, Size(ANALYSIS_MAX_DIM, ANALYSIS_MAX_DIM), null)
                if (thumb.width >= 2 && thumb.height >= 2) return thumb
                thumb.recycle()
            } catch (_: Exception) {
                // Fall back to stream decoding below.
            }
        }
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(item.contentUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > ANALYSIS_MAX_DIM ||
                bounds.outHeight / sample > ANALYSIS_MAX_DIM
            ) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            resolver.openInputStream(item.contentUri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    private fun requireDatabase(): ExploreDatabase {
        return database ?: ExploreDatabase(appContext).also { database = it }
    }

    @Synchronized
    private fun closeDatabase() {
        database?.close()
        database = null
    }

    companion object {
        private const val ANALYSIS_MAX_DIM = 640
        private const val INDEX_BATCH_SIZE = 24
        private const val ANALYSIS_PARALLELISM = 4

        fun hasMediaLocationPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_MEDIA_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
}

@Composable
fun rememberExploreController(
    prefs: GaleryPreferences,
): ExploreController {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    return remember(context, prefs, scope) {
        ExploreController(context = context, prefs = prefs, scope = scope)
    }
}
