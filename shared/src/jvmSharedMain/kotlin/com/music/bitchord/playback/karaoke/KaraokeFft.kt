package com.music.bitchord.playback.karaoke

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.PI

/** Iterative radix-2 FFT for any power-of-two size (model 4096, sink-scaled cuts). */
internal object KaraokeFft {
    const val SIZE = 4096
    private class Tables(val reversed: IntArray, val cos: FloatArray, val sin: FloatArray)
    private val cache = HashMap<Int, Tables>()
    private fun tables(size: Int): Tables = synchronized(cache) {
        cache.getOrPut(size) {
            val bits = Integer.numberOfTrailingZeros(size)
            val reversed = IntArray(size) { i ->
                var value = i; var j = 0
                repeat(bits) { j = (j shl 1) or (value and 1); value = value shr 1 }
                j
            }
            Tables(
                reversed,
                FloatArray(size / 2) { cos(2.0 * PI * it / size).toFloat() },
                FloatArray(size / 2) { sin(2.0 * PI * it / size).toFloat() },
            )
        }
    }
    fun transform(re: FloatArray, im: FloatArray, inverse: Boolean) {
        val size = re.size
        require(size > 0 && size and (size - 1) == 0 && im.size == size)
        val tables = tables(size)
        for (i in 0 until size) {
            val j = tables.reversed[i]
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        val sign = if (inverse) 1f else -1f
        var length = 2
        while (length <= size) {
            val half = length / 2
            val stride = size / length
            var start = 0
            while (start < size) {
                for (k in 0 until half) {
                    val wr = tables.cos[k * stride]
                    val wi = sign * tables.sin[k * stride]
                    val a = start + k
                    val b = a + half
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr; im[b] = im[a] - ti
                    re[a] += tr; im[a] += ti
                }
                start += length
            }
            length = length shl 1
        }
        if (inverse) for (i in 0 until size) { re[i] /= size; im[i] /= size }
    }
}
