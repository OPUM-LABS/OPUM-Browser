package ch.opumlabs.opumbrowser.editor.core

import java.nio.FloatBuffer

class TextureRenderer {
    var program: Int = 0
    var samplerLoc: Int = 0
    var positionLoc: Int = 0
    var texCoordLoc: Int = 0
    var texVertices: FloatBuffer? = null
    var posVertices: FloatBuffer? = null
    var viewWidth: Int = 0
    var viewHeight: Int = 0
    var texWidth: Int = 0
    var texHeight: Int = 0

    fun computeOutputVertices() {
        val bottom: Float
        val floatBuffer = posVertices ?: return
        var ratio = (viewWidth.toFloat() / viewHeight) / (texWidth.toFloat() / texHeight)
        var right = 1.0f
        var left = -1.0f
        if (ratio > 1.0f) {
            val scaledLeft = (-1.0f) / ratio
            val scaledRight = 1.0f / ratio
            ratio = 1.0f
            right = scaledRight
            left = scaledLeft
            bottom = -1.0f
        } else {
            bottom = -ratio
        }
        floatBuffer.put(floatArrayOf(left, bottom, right, bottom, left, ratio, right, ratio)).position(0)
    }

    companion object {
        val texCoords: FloatArray = floatArrayOf(0.0f, 1.0f, 1.0f, 1.0f, 0.0f, 0.0f, 1.0f, 0.0f)
        val vertexCoords: FloatArray = floatArrayOf(-1.0f, -1.0f, 1.0f, -1.0f, -1.0f, 1.0f, 1.0f, 1.0f)
    }
}
