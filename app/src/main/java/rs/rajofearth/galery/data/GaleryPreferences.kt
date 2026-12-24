package rs.rajofearth.galery.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException

internal enum class GalleryAppearance {
    System, Light, Dark;

    fun usesLightPalette(systemDark: Boolean): Boolean = when (this) {
        System -> !systemDark
        Light -> true
        Dark -> false
    }
}

class GaleryPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("galery", Context.MODE_PRIVATE)

    internal var appearance: GalleryAppearance
        get() {
            val value = preferences.getString(APPEARANCE, null)
            return GalleryAppearance.entries.firstOrNull { it.name == value } ?: GalleryAppearance.System
        }
        set(value) {
            preferences.edit { putString(APPEARANCE, value.name) }
        }

    var layout: MediaLayout
        get() = MediaLayout.entries.firstOrNull { it.name == preferences.getString(LAYOUT, null) }
            ?: MediaLayout.Mosaic
        set(value) {
            preferences.edit { putString(LAYOUT, value.name) }
        }

    var sort: MediaSort
        get() {
            val fieldName = preferences.getString(SORT_FIELD, null)
            val field = MediaSortField.entries.firstOrNull { it.name == fieldName } ?: MediaSortField.Date
            return MediaSort(field, preferences.getBoolean(SORT_DESCENDING, true))
        }
        set(value) {
            preferences.edit {
                putString(SORT_FIELD, value.field.name)
                putBoolean(SORT_DESCENDING, value.descending)
            }
        }

    val favoriteKeys: Set<String>
        get() = preferences.getStringSet(FAVORITES, null).orEmpty().toSet()

    fun toggleFavorite(key: String): Set<String> = toggleFavorites(setOf(key))

    fun toggleFavorites(keys: Set<String>): Set<String> = synchronized(preferences) {
        val current = favoriteKeys
        val updated = if (current.containsAll(keys)) current - keys else current + keys
        if (updated != current) {
            preferences.edit { putStringSet(FAVORITES, updated) }
        }
        updated
    }

    fun pruneFavorites(
        items: List<MediaItem>,
        trashedKeys: Set<String> = emptySet(),
        mountedVolumes: Set<String>? = null,
    ): Set<String> = synchronized(preferences) {
        val current = favoriteKeys
        if (current.isEmpty()) return@synchronized current
        val activeKeys = items.mapTo(HashSet(items.size)) { it.key }
        val remaining = current.filterTo(mutableSetOf()) { key ->
            key in activeKeys ||
                key in trashedKeys ||
                (mountedVolumes != null && volumeFromKey(key)?.let { it !in mountedVolumes } == true)
        }
        if (remaining != current) {
            preferences.edit { putStringSet(FAVORITES, remaining) }
        }
        remaining
    }

    val pinnedAlbumKeys: Set<String>
        get() = preferences.getStringSet(PINNED_ALBUMS, null).orEmpty().toSet()

    fun togglePinnedAlbum(key: String): Set<String> = synchronized(preferences) {
        val current = pinnedAlbumKeys
        val updated = if (key in current) current - key else current + key
        preferences.edit { putStringSet(PINNED_ALBUMS, updated) }
        updated
    }

    val recentSearches: List<String>
        get() {
            val raw = preferences.getString(RECENT_SEARCHES, null) ?: return emptyList()
            return try {
                val array = JSONArray(raw)
                buildList(array.length()) {
                    for (i in 0 until array.length()) {
                        val entry = array.optString(i).trim()
                        if (entry.isNotEmpty()) add(entry)
                    }
                }.take(MAX_RECENT_SEARCHES)
            } catch (_: JSONException) {
                emptyList()
            }
        }

    fun recordSearch(query: String): List<String> = synchronized(preferences) {
        val normalized = query.trim()
        val current = recentSearches
        if (normalized.isEmpty()) return@synchronized current
        val updated = (listOf(normalized) + current.filterNot { it.equals(normalized, ignoreCase = true) })
            .take(MAX_RECENT_SEARCHES)
        if (updated != current) {
            preferences.edit { putString(RECENT_SEARCHES, JSONArray(updated).toString()) }
        }
        updated
    }

    fun removeRecentSearch(query: String): List<String> = synchronized(preferences) {
        val current = recentSearches
        val updated = current.filterNot { it == query }
        if (updated != current) {
            preferences.edit { putString(RECENT_SEARCHES, JSONArray(updated).toString()) }
        }
        updated
    }

    fun clearRecentSearches(): List<String> = synchronized(preferences) {
        if (preferences.contains(RECENT_SEARCHES)) {
            preferences.edit { remove(RECENT_SEARCHES) }
        }
        emptyList()
    }

    var exploreEnabled: Boolean
        get() = preferences.getBoolean(EXPLORE_ENABLED, false)
        set(value) {
            preferences.edit { putBoolean(EXPLORE_ENABLED, value) }
        }

    var explorePackVersion: Int
        get() = preferences.getInt(EXPLORE_PACK_VERSION, 0)
        set(value) {
            preferences.edit { putInt(EXPLORE_PACK_VERSION, value) }
        }

    var exploreIndexedCount: Int
        get() = preferences.getInt(EXPLORE_INDEXED_COUNT, 0)
        set(value) {
            preferences.edit { putInt(EXPLORE_INDEXED_COUNT, value) }
        }

    private companion object {
        const val APPEARANCE = "appearance"
        const val LAYOUT = "media_layout"
        const val SORT_FIELD = "media_sort_field"
        const val SORT_DESCENDING = "media_sort_descending"
        const val FAVORITES = "favorite_keys"
        const val PINNED_ALBUMS = "pinned_album_keys"
        const val RECENT_SEARCHES = "recent_searches"
        const val EXPLORE_ENABLED = "explore_enabled"
        const val EXPLORE_PACK_VERSION = "explore_pack_version"
        const val EXPLORE_INDEXED_COUNT = "explore_indexed_count"
        const val MAX_RECENT_SEARCHES = 6
    }
}

private fun volumeFromKey(key: String): String? {
    val prefix = "content://media/"
    if (!key.startsWith(prefix)) return null
    return key.substring(prefix.length).substringBefore('/', missingDelimiterValue = "").ifEmpty { null }
}
