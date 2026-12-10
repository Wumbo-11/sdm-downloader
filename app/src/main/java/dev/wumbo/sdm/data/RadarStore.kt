package dev.wumbo.sdm.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RadarItem(
    val url: String,
    val title: String,
    val sourceLabel: String,
    val cookie: String = "",
    val referer: String = "",
    val userAgent: String = "",
    val detectedAt: Long = System.currentTimeMillis()
)

object RadarStore {
    private val _items = MutableStateFlow<List<RadarItem>>(emptyList())
    val items: StateFlow<List<RadarItem>> = _items.asStateFlow()

    fun add(item: RadarItem) {
        if (item.url.isBlank()) return
        _items.update { list ->
            if (list.any { it.url == item.url }) list
            else (listOf(item) + list).take(25)
        }
    }

    fun remove(url: String) {
        _items.update { list -> list.filterNot { it.url == url } }
    }

    fun clear() {
        _items.value = emptyList()
    }
}
