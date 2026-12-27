package com.siyagh.dossizo.engine.pdf

import com.tom_roush.pdfbox.contentstream.PDFStreamEngine
import com.tom_roush.pdfbox.contentstream.operator.DrawObject
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.contentstream.operator.state.Concatenate
import com.tom_roush.pdfbox.contentstream.operator.state.Restore
import com.tom_roush.pdfbox.contentstream.operator.state.Save
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDPage
import java.util.IdentityHashMap
import kotlin.math.max

/** Taille d'affichage maximale, en points, d'une image dans tout le document. */
class DrawnSize(var width: Float, var height: Float)

/**
 * Relève les images dessinées par les pages et leur taille d'affichage. Une image partagée
 * n'apparaît qu'une fois. Les images atteintes autrement (motifs, annotations) ne sont pas
 * listées, donc jamais modifiées.
 */
class DrawnImageFinder : PDFStreamEngine() {
    val images = IdentityHashMap<COSStream, DrawnSize>()
    private var unit = 1f

    init {
        addOperator(Concatenate())
        addOperator(Save())
        addOperator(Restore())
        addOperator(DrawObject())
    }

    fun visit(page: PDPage) {
        unit = page.cosObject.getFloat(COSName.getPDFName("UserUnit"), 1f)
        processPage(page)
    }

    override fun processOperator(operator: Operator, operands: List<COSBase>) {
        if (operator.name == "Do") {
            val image = imageNamed(operands.firstOrNull() as? COSName)
            if (image != null) {
                val matrix = graphicsState.currentTransformationMatrix
                val width = matrix.scalingFactorX * unit
                val height = matrix.scalingFactorY * unit
                val known = images.getOrPut(image) { DrawnSize(0f, 0f) }
                known.width = max(known.width, width)
                known.height = max(known.height, height)
                return
            }
        }
        super.processOperator(operator, operands)
    }

    private fun imageNamed(name: COSName?): COSStream? {
        if (name == null) return null
        val objects = resources?.cosObject?.getDictionaryObject(COSName.XOBJECT) as? COSDictionary
        val stream = objects?.getDictionaryObject(name) as? COSStream
        return stream?.takeIf { it.getCOSName(COSName.SUBTYPE) == COSName.IMAGE }
    }
}
