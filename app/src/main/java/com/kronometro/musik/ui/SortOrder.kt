package com.kronometro.musik.ui

enum class SortOrder(val apiValue: String, val label: String) {
    TITLE_ASC("titulo-asc", "Título (A-Z)"),
    TITLE_DESC("titulo-desc", "Título (Z-A)"),
    ARTIST_ASC("artista-asc", "Artista (A-Z)"),
    ARTIST_DESC("artista-desc", "Artista (Z-A)")
}
