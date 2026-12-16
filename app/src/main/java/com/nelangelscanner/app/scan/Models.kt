package com.nelangelscanner.app.scan

import java.io.File

enum class ScanMode { DOCUMENT, ID_CARD, IMAGES }

enum class PageFilter(val label: String) {
    ORIGINAL("Original"),
    AUTO("Mejorado"),
    MAGIC("Mágico"),
    DOCUMENT("Texto"),
    GRAYSCALE("Grises"),
    PHOTOCOPY("Fotocopia"),
    BLACK_WHITE("B/N"),
    VIVID("Vivo")
}

/** Esquina normalizada (0..1) respecto al ancho/alto de la imagen. */
data class Corner(val x: Float, val y: Float)

/**
 * Página del escaneo en curso. La imagen original vive en [file] (JPEG ya orientado);
 * recorte, filtro, ajustes y rotación se aplican de forma no destructiva.
 * Orden de [corners]: arriba-izquierda, arriba-derecha, abajo-derecha, abajo-izquierda.
 * [brightness] y [contrast] van de -50 a 50.
 */
data class ScanPage(
    val id: String,
    val file: File,
    val corners: List<Corner>,
    val filter: PageFilter = PageFilter.AUTO,
    val rotation: Int = 0,
    val brightness: Int = 0,
    val contrast: Int = 0
)
