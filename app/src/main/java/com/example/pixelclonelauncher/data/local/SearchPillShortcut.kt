package com.example.pixelclonelauncher.data.local

/**
 * Available actions for the 3rd button inside the bottom Pixel-style search pill.
 */
enum class SearchPillShortcut(val storageValue: String) {
    GEMINI_LIVE("gemini_live"),
    TRANSLATE("translate"),
    SONG_SEARCH("song_search"),
    WEATHER("weather"),
    DICTIONARY("dictionary");

    companion object {
        fun fromStorageValue(value: String?): SearchPillShortcut =
            entries.firstOrNull { it.storageValue == value } ?: GEMINI_LIVE
    }
}
