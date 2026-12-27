package com.siyagh.dossizo.engine.pdf

enum class PdfLevel(val dpi: Int, val quality: Int) {
    LIGHT(96, 45),
    BALANCED(150, 65),
    QUALITY(200, 80),
}
