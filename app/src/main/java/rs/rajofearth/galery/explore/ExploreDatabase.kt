package rs.rajofearth.galery.explore

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import java.io.File
import java.util.Locale

data class MediaPlaceRecord(
    val cellKey: String,
    val label: String,
    val lat: Double,
    val lon: Double,
)

data class ExplorePeopleGroup(
    val clusterId: Int,
    val mediaKeys: List<String>,
)

data class ExplorePlaceGroup(
    val cellKey: String,
    val label: String,
    val mediaKeys: List<String>,
)

data class ExploreCategoryGroup(
    val category: ExploreCategory,
    val mediaKeys: List<String>,
)

data class ExploreSnapshot(
    val indexedCount: Int = 0,
    val peopleGroups: List<ExplorePeopleGroup> = emptyList(),
    val placeGroups: List<ExplorePlaceGroup> = emptyList(),
    val categoryGroups: List<ExploreCategoryGroup> = emptyList(),
)

data class IndexedSignature(
    val dateModified: Long,
    val sizeBytes: Long,
)

data class IndexedMediaRow(
    val mediaKey: String,
    val dateModified: Long,
    val sizeBytes: Long,
    val faceDescriptors: List<FloatArray>,
    val place: MediaPlaceRecord?,
    val categories: Set<ExploreCategory>,
    val searchableText: String,
)

class ExploreDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION,
) {
    private val lock = Any()

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS indexed_media (
                media_key TEXT PRIMARY KEY,
                date_modified INTEGER NOT NULL,
                size_bytes INTEGER NOT NULL,
                indexed_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_faces (
                media_key TEXT NOT NULL,
                cluster_id INTEGER NOT NULL,
                descriptor BLOB NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_faces_key ON media_faces(media_key)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_faces_cluster ON media_faces(cluster_id)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_places (
                media_key TEXT PRIMARY KEY,
                cell_key TEXT NOT NULL,
                label TEXT NOT NULL,
                lat REAL NOT NULL,
                lon REAL NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_places_cell ON media_places(cell_key)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_categories (
                media_key TEXT NOT NULL,
                category TEXT NOT NULL,
                PRIMARY KEY(media_key, category)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS media_text_fts USING fts4(media_key, content)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS indexed_media")
        db.execSQL("DROP TABLE IF EXISTS media_faces")
        db.execSQL("DROP TABLE IF EXISTS media_places")
        db.execSQL("DROP TABLE IF EXISTS media_categories")
        db.execSQL("DROP TABLE IF EXISTS media_text_fts")
        onCreate(db)
    }

    fun indexedKeys(): Set<String> = synchronized(lock) {
        val keys = HashSet<String>()
        readableDatabase.rawQuery("SELECT media_key FROM indexed_media", null).use { cursor ->
            while (cursor.moveToNext()) {
                keys.add(cursor.getString(0))
            }
        }
        keys
    }

    fun indexedCount(): Int = synchronized(lock) {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM indexed_media", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun indexedSignatures(): Map<String, IndexedSignature> = synchronized(lock) {
        val result = HashMap<String, IndexedSignature>()
        readableDatabase.rawQuery(
            "SELECT media_key, date_modified, size_bytes FROM indexed_media",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result[cursor.getString(0)] = IndexedSignature(
                    dateModified = cursor.getLong(1),
                    sizeBytes = cursor.getLong(2),
                )
            }
        }
        result
    }

    fun upsertItem(
        mediaKey: String,
        dateModified: Long,
        sizeBytes: Long,
        faceDescriptors: List<FloatArray>,
        place: MediaPlaceRecord?,
        categories: Set<ExploreCategory>,
        searchableText: String,
        indexedAt: Long = System.currentTimeMillis(),
    ) = upsertItems(
        rows = listOf(
            IndexedMediaRow(
                mediaKey = mediaKey,
                dateModified = dateModified,
                sizeBytes = sizeBytes,
                faceDescriptors = faceDescriptors,
                place = place,
                categories = categories,
                searchableText = searchableText,
            ),
        ),
        indexedAt = indexedAt,
    )

    fun upsertItems(
        rows: List<IndexedMediaRow>,
        indexedAt: Long = System.currentTimeMillis(),
    ) {
        if (rows.isEmpty()) return
        synchronized(lock) {
            val db = writableDatabase
            db.transaction {
                for (row in rows) {
                    val mediaKey = row.mediaKey
                    val mediaValues = ContentValues().apply {
                        put("media_key", mediaKey)
                        put("date_modified", row.dateModified)
                        put("size_bytes", row.sizeBytes)
                        put("indexed_at", indexedAt)
                    }
                    insertWithOnConflict("indexed_media", null, mediaValues, SQLiteDatabase.CONFLICT_REPLACE)

                    delete("media_faces", "media_key = ?", arrayOf(mediaKey))
                    for (descriptor in row.faceDescriptors) {
                        val faceValues = ContentValues().apply {
                            put("media_key", mediaKey)
                            put("cluster_id", 0)
                            put("descriptor", OnDeviceFaceIndexer.encodeDescriptor(descriptor))
                        }
                        insert("media_faces", null, faceValues)
                    }

                    delete("media_places", "media_key = ?", arrayOf(mediaKey))
                    val place = row.place
                    if (place != null) {
                        val placeValues = ContentValues().apply {
                            put("media_key", mediaKey)
                            put("cell_key", place.cellKey)
                            put("label", place.label)
                            put("lat", place.lat)
                            put("lon", place.lon)
                        }
                        insertWithOnConflict("media_places", null, placeValues, SQLiteDatabase.CONFLICT_REPLACE)
                    }

                    delete("media_categories", "media_key = ?", arrayOf(mediaKey))
                    for (category in row.categories) {
                        val catValues = ContentValues().apply {
                            put("media_key", mediaKey)
                            put("category", category.id)
                        }
                        insertWithOnConflict("media_categories", null, catValues, SQLiteDatabase.CONFLICT_REPLACE)
                    }

                    delete("media_text_fts", "media_key = ?", arrayOf(mediaKey))
                    if (row.searchableText.isNotBlank()) {
                        val textValues = ContentValues().apply {
                            put("media_key", mediaKey)
                            put("content", row.searchableText)
                        }
                        insert("media_text_fts", null, textValues)
                    }
                }
            }
        }
    }

    fun recomputeFaceClusters(similarityThreshold: Float = 0.50f) {
        synchronized(lock) {
            val rows = mutableListOf<Pair<Long, FaceSample>>()
            readableDatabase.rawQuery("SELECT rowid, media_key, descriptor FROM media_faces", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val rowId = cursor.getLong(0)
                    val key = cursor.getString(1)
                    val descriptor = OnDeviceFaceIndexer.decodeDescriptor(cursor.getBlob(2))
                    if (descriptor.isNotEmpty()) {
                        rows.add(rowId to FaceSample(key, descriptor))
                    }
                }
            }
            if (rows.isEmpty()) return

            val prepared = OnDeviceFaceIndexer.standardizeDescriptors(rows.map { it.second.descriptor })
            val preparedRows = rows.mapIndexed { index, (rowId, sample) ->
                rowId to FaceSample(sample.mediaKey, prepared[index])
            }
            val clusters = OnDeviceFaceIndexer.clusterFaces(
                detections = preparedRows.map { it.second },
                similarityThreshold = similarityThreshold,
                standardize = false,
            )
            if (clusters.isEmpty()) return
            val db = writableDatabase
            db.transaction {
                val update = compileStatement("UPDATE media_faces SET cluster_id = ? WHERE rowid = ?")
                for ((rowId, sample) in preparedRows) {
                    var bestClusterId = 0
                    var bestSim = -1f
                    for (cluster in clusters) {
                        val sim = OnDeviceFaceIndexer.cosineSimilarity(sample.descriptor, cluster.centroid)
                        if (sim > bestSim) {
                            bestSim = sim
                            bestClusterId = cluster.clusterId
                        }
                    }
                    update.bindLong(1, bestClusterId.toLong())
                    update.bindLong(2, rowId)
                    update.executeUpdateDelete()
                }
                update.close()
            }
        }
    }

    fun pruneRemoved(validKeys: Set<String>): Int = synchronized(lock) {
        val stale = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT media_key FROM indexed_media", null).use { cursor ->
            while (cursor.moveToNext()) {
                val key = cursor.getString(0)
                if (key !in validKeys) stale.add(key)
            }
        }
        if (stale.isEmpty()) return 0

        val db = writableDatabase
        db.transaction {
            for (key in stale) {
                val arg = arrayOf(key)
                delete("indexed_media", "media_key = ?", arg)
                delete("media_faces", "media_key = ?", arg)
                delete("media_places", "media_key = ?", arg)
                delete("media_categories", "media_key = ?", arg)
                delete("media_text_fts", "media_key = ?", arg)
            }
        }
        stale.size
    }

    fun loadSnapshot(): ExploreSnapshot = synchronized(lock) {
        val db = readableDatabase
        var indexedCount = 0
        db.rawQuery("SELECT COUNT(*) FROM indexed_media", null).use { cursor ->
            if (cursor.moveToFirst()) indexedCount = cursor.getInt(0)
        }

        val clusterMap = LinkedHashMap<Int, LinkedHashSet<String>>()
        db.rawQuery(
            "SELECT cluster_id, media_key FROM media_faces WHERE cluster_id > 0 ORDER BY cluster_id ASC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val clusterId = cursor.getInt(0)
                val key = cursor.getString(1)
                clusterMap.getOrPut(clusterId) { linkedSetOf() }.add(key)
            }
        }
        val peopleGroups = clusterMap.entries
            .filter { it.value.size >= 2 }
            .sortedByDescending { it.value.size }
            .map { (id, keys) -> ExplorePeopleGroup(clusterId = id, mediaKeys = keys.toList()) }

        val placeLabelByCell = LinkedHashMap<String, String>()
        val placeKeysByCell = LinkedHashMap<String, LinkedHashSet<String>>()
        db.rawQuery("SELECT cell_key, label, media_key FROM media_places", null).use { cursor ->
            while (cursor.moveToNext()) {
                val cellKey = cursor.getString(0)
                val label = cursor.getString(1)
                val mediaKey = cursor.getString(2)
                placeLabelByCell.putIfAbsent(cellKey, label)
                placeKeysByCell.getOrPut(cellKey) { linkedSetOf() }.add(mediaKey)
            }
        }
        val placeGroups = placeKeysByCell.entries
            .sortedByDescending { it.value.size }
            .map { (cellKey, keys) ->
                ExplorePlaceGroup(
                    cellKey = cellKey,
                    label = placeLabelByCell[cellKey].orEmpty(),
                    mediaKeys = keys.toList(),
                )
            }

        val categoryMap = LinkedHashMap<ExploreCategory, LinkedHashSet<String>>()
        db.rawQuery("SELECT category, media_key FROM media_categories", null).use { cursor ->
            while (cursor.moveToNext()) {
                val category = ExploreCategory.fromId(cursor.getString(0)) ?: continue
                val mediaKey = cursor.getString(1)
                categoryMap.getOrPut(category) { linkedSetOf() }.add(mediaKey)
            }
        }
        val categoryGroups = ExploreCategory.entries.mapNotNull { category ->
            val keys = categoryMap[category]
            if (keys.isNullOrEmpty()) null else ExploreCategoryGroup(category, keys.toList())
        }

        ExploreSnapshot(
            indexedCount = indexedCount,
            peopleGroups = peopleGroups,
            placeGroups = placeGroups,
            categoryGroups = categoryGroups,
        )
    }

    fun searchText(query: String): Set<String> = synchronized(lock) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptySet()

        val db = readableDatabase
        val matches = LinkedHashSet<String>()
        val terms = SEARCH_TERM_REGEX.findAll(trimmed)
            .map { it.value.lowercase(Locale.US) }
            .distinct()
            .toList()

        if (terms.isNotEmpty()) {
            val ftsQuery = terms.joinToString(" ") { "$it*" }
            try {
                db.rawQuery(
                    "SELECT media_key FROM media_text_fts WHERE content MATCH ?",
                    arrayOf(ftsQuery),
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        matches.add(cursor.getString(0))
                    }
                }
            } catch (_: SQLiteException) {
                // Ignore malformed FTS query edge cases.
            }
        }

        val likePattern = "%${trimmed.lowercase(Locale.US)}%"
        db.rawQuery(
            "SELECT media_key FROM media_places WHERE lower(label) LIKE ?",
            arrayOf(likePattern),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                matches.add(cursor.getString(0))
            }
        }

        db.rawQuery(
            "SELECT media_key FROM media_categories WHERE lower(category) LIKE ?",
            arrayOf(likePattern),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                matches.add(cursor.getString(0))
            }
        }

        for (term in terms) {
            val termPattern = "%$term%"
            db.rawQuery(
                "SELECT media_key FROM media_places WHERE lower(label) LIKE ?",
                arrayOf(termPattern),
            ).use { cursor ->
                while (cursor.moveToNext()) matches.add(cursor.getString(0))
            }
            db.rawQuery(
                "SELECT media_key FROM media_categories WHERE lower(category) LIKE ?",
                arrayOf(termPattern),
            ).use { cursor ->
                while (cursor.moveToNext()) matches.add(cursor.getString(0))
            }
        }

        matches
    }

    companion object {
        const val DB_NAME = "explore.db"
        private const val DB_VERSION = 2
        private val SEARCH_TERM_REGEX = Regex("[\\p{L}\\p{N}]+")

        fun databaseSizeBytes(context: Context): Long {
            val base = context.applicationContext.getDatabasePath(DB_NAME)
            val parent = base.parentFile ?: return 0L
            val files = listOf(
                base,
                File(parent, "$DB_NAME-wal"),
                File(parent, "$DB_NAME-shm"),
                File(parent, "$DB_NAME-journal"),
            )
            return files.sumOf { if (it.isFile) it.length() else 0L }
        }

        fun deleteDatabase(context: Context): Boolean {
            return context.applicationContext.deleteDatabase(DB_NAME)
        }
    }
}
