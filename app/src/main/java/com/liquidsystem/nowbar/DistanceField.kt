package com.liquidsystem.nowbar

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Turns a shape mask into a signed distance field. Blending two fields and cutting at the middle
 * value gives a real shape morph (outline deforming), not a cross-fade.
 */
object DistanceField {
    private const val FAR = 1e12

    /** @return one value 0..255 per pixel: below 128 is inside the shape, above is outside. */
    fun encode(inside: BooleanArray, width: Int, height: Int, range: Float): IntArray {
        require(inside.size == width * height)
        val toInside = squaredDistances(width, height) { inside[it] }
        val toOutside = squaredDistances(width, height) { !inside[it] }
        return IntArray(inside.size) { i ->
            val signed = if (inside[i]) -(sqrt(toOutside[i]) - .5) else sqrt(toInside[i]) - .5
            ((signed / (2.0 * range) + .5) * 255.0).coerceIn(0.0, 255.0).roundToInt()
        }
    }

    // Felzenszwalb & Huttenlocher: exact squared distance, columns then rows.
    private fun squaredDistances(width: Int, height: Int, isSeed: (Int) -> Boolean): DoubleArray {
        val grid = DoubleArray(width * height) { if (isSeed(it)) 0.0 else FAR }
        val n = maxOf(width, height)
        val line = DoubleArray(n)
        val out = DoubleArray(n)
        val parabola = IntArray(n)
        val bound = DoubleArray(n + 1)
        fun pass(length: Int) {
            var k = 0
            parabola[0] = 0
            bound[0] = -FAR
            bound[1] = FAR
            for (q in 1 until length) {
                var s = cross(line, q, parabola[k])
                while (k > 0 && s <= bound[k]) {
                    k--
                    s = cross(line, q, parabola[k])
                }
                k++
                parabola[k] = q
                bound[k] = s
                bound[k + 1] = FAR
            }
            k = 0
            for (q in 0 until length) {
                while (bound[k + 1] < q) k++
                val d = (q - parabola[k]).toDouble()
                out[q] = d * d + line[parabola[k]]
            }
        }
        for (x in 0 until width) {
            for (y in 0 until height) line[y] = grid[y * width + x]
            pass(height)
            for (y in 0 until height) grid[y * width + x] = out[y]
        }
        for (y in 0 until height) {
            for (x in 0 until width) line[x] = grid[y * width + x]
            pass(width)
            for (x in 0 until width) grid[y * width + x] = out[x]
        }
        return grid
    }

    private fun cross(line: DoubleArray, q: Int, p: Int): Double =
        ((line[q] + q.toDouble() * q) - (line[p] + p.toDouble() * p)) / (2.0 * q - 2.0 * p)
}
