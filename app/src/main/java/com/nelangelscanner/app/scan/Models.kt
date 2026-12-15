package com.nelangelscanner.app.scan

import java.io.File

enum class ScanMode { DOCUMENT, ID_CARD, IMAGES }

enum class PageFilter(val label: String) {
    ORIGINAL("Original"),
    AUTO("Mejorado"),
    GRAYSCALE("Grises"),
    BLACK_WHITE("Blanco y negro")
}

/** Esquina normalizada (0..1) respecto al ancho/alto de la imagen. */
data class Corner(val x: Float, val y: Float)

/**
 * Página del escaneo en curso. La imagen original vive en [file] (JPEG ya orientado);
 * el recorte, el filtro y la rotación se aplican de forma no destructiva.
 * Orden de [corners]: arriba-izquierda, arriba-derecha, abajo-derecha, abajo-izquierda.
 */
data class ScanPage(
    val id: String,
    val file: File,
    val corners: List<Corner>,
    val filter: PageFilter = PageFilter.AUTO,
    val rotation: Int = 0
)
