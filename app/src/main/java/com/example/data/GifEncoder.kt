package com.example.data

import android.graphics.Bitmap
import java.io.BufferedOutputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin GIF89a animated encoder with fast Median-Cut 256-color quantization
 * and hash-table LZW compression. Supports custom framerates and loop counts.
 */
class GifEncoder(
    private val outputStream: OutputStream,
    private val width: Int,
    private val height: Int,
    fps: Int,
    private val repeatCount: Int?
) {
    private val out = BufferedOutputStream(outputStream, 64 * 1024)
    private val delayCentiseconds: Int = (100f / fps.coerceIn(1, 30)).roundToInt().coerceIn(3, 65535)

    private var started = false
    private var frameIndex = 0

    // Reusable LZW encoder state
    private val hashTab = IntArray(HSIZE)
    private val codeTab = IntArray(HSIZE)
    private val accum = ByteArray(256)
    private var accumCount = 0
    private var curAccum = 0
    private var curBits = 0
    private var nBits = INIT_BITS
    private var maxCode = (1 shl INIT_BITS) - 1
    private var freeEnt = FIRST_FREE
    private var clearFlag = false

    fun addFrame(bitmap: Bitmap) {
        val scaled = if (bitmap.width != width || bitmap.height != height) {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        } else {
            bitmap
        }

        val argbPixels = IntArray(width * height)
        scaled.getPixels(argbPixels, 0, width, 0, 0, width, height)
        if (scaled !== bitmap) {
            scaled.recycle()
        }

        val palette = quantizeMedianCut(argbPixels)
        val indexed = mapPixelsToPalette(argbPixels, palette)

        if (!started) {
            writeHeaderAndGct(palette)
            writeNetscapeLoopExtension()
            started = true
        }

        writeGraphicControlExtension()
        writeImageDescriptor(useLocalColorTable = frameIndex > 0, palette = palette)
        writeLzwImageData(indexed)
        frameIndex++
    }

    fun finish() {
        if (started) {
            out.write(0x3B) // GIF Trailer
        }
        out.flush()
    }

    private fun writeHeaderAndGct(palette: IntArray) {
        // Header: GIF89a
        out.write('G'.code)
        out.write('I'.code)
        out.write('F'.code)
        out.write('8'.code)
        out.write('9'.code)
        out.write('a'.code)

        // Logical Screen Descriptor
        writeShortLe(width)
        writeShortLe(height)
        out.write(0xF7) // GCT flag=1, ColorRes=7, Sort=0, GCT size=7 (256 colors)
        out.write(0x00) // Background color index
        out.write(0x00) // Pixel aspect ratio

        // Global Color Table (256 * 3 bytes)
        writeColorTable(palette)
    }

    private fun writeNetscapeLoopExtension() {
        // null repeatCount => omit Netscape extension so viewers play exactly once
        val loopValue = repeatCount ?: return
        val clamped = loopValue.coerceIn(0, 65535)

        out.write(0x21) // Extension Introducer
        out.write(0xFF) // Application Extension Label
        out.write(11)   // Block Size
        val appId = "NETSCAPE2.0"
        for (ch in appId) {
            out.write(ch.code)
        }
        out.write(0x03) // Sub-block size
        out.write(0x01) // Sub-block ID
        writeShortLe(clamped)
        out.write(0x00) // Block Terminator
    }

    private fun writeGraphicControlExtension() {
        out.write(0x21) // Extension Introducer
        out.write(0xF9) // Graphic Control Label
        out.write(0x04) // Block Size
        out.write(0x00) // Disposal=0, UserInput=0, Transparency=0
        writeShortLe(delayCentiseconds)
        out.write(0x00) // Transparent Color Index
        out.write(0x00) // Block Terminator
    }

    private fun writeImageDescriptor(useLocalColorTable: Boolean, palette: IntArray) {
        out.write(0x2C) // Image Separator
        writeShortLe(0) // Left
        writeShortLe(0) // Top
        writeShortLe(width)
        writeShortLe(height)
        if (useLocalColorTable) {
            out.write(0x87) // LCT flag=1, Interlace=0, Sort=0, LCT size=7 (256 colors)
            writeColorTable(palette)
        } else {
            out.write(0x00) // Use Global Color Table
        }
    }

    private fun writeColorTable(palette: IntArray) {
        for (i in 0 until 256) {
            val rgb = if (i < palette.size) palette[i] else 0
            out.write((rgb ushr 16) and 0xFF)
            out.write((rgb ushr 8) and 0xFF)
            out.write(rgb and 0xFF)
        }
    }

    private fun writeLzwImageData(pixels: ByteArray) {
        out.write(MIN_CODE_SIZE) // 8 bits for 256-color palette

        accumCount = 0
        curAccum = 0
        curBits = 0
        nBits = INIT_BITS
        maxCode = (1 shl INIT_BITS) - 1
        freeEnt = FIRST_FREE
        clearFlag = false
        clearHash()

        outputCode(CLEAR_CODE)

        if (pixels.isNotEmpty()) {
            var ent = pixels[0].toInt() and 0xFF
            for (i in 1 until pixels.size) {
                val c = pixels[i].toInt() and 0xFF
                val fcode = (c shl MAX_BITS) + ent
                var h = ((c shl 4) xor ent)
                if (h >= HSIZE) h %= HSIZE

                if (hashTab[h] == fcode) {
                    ent = codeTab[h]
                    continue
                }

                var found = false
                if (hashTab[h] >= 0) {
                    val disp = if (h == 0) 1 else HSIZE - h
                    while (true) {
                        h -= disp
                        if (h < 0) h += HSIZE
                        if (hashTab[h] == fcode) {
                            ent = codeTab[h]
                            found = true
                            break
                        }
                        if (hashTab[h] < 0) break
                    }
                }
                if (found) continue

                outputCode(ent)
                ent = c
                if (freeEnt < MAX_TABLE_SIZE) {
                    codeTab[h] = freeEnt++
                    hashTab[h] = fcode
                } else {
                    clearHash()
                    freeEnt = FIRST_FREE
                    clearFlag = true
                    outputCode(CLEAR_CODE)
                }
            }
            outputCode(ent)
        }

        outputCode(EOF_CODE)
        flushBits()
        out.write(0x00) // Block Terminator
    }

    private fun clearHash() {
        hashTab.fill(-1)
    }

    private fun outputCode(code: Int) {
        curAccum = curAccum and MASKS[curBits]
        if (curBits > 0) {
            curAccum = curAccum or (code shl curBits)
        } else {
            curAccum = code
        }
        curBits += nBits

        while (curBits >= 8) {
            writeSubBlockByte((curAccum and 0xFF).toByte())
            curAccum = curAccum ushr 8
            curBits -= 8
        }

        if (freeEnt > maxCode || clearFlag) {
            if (clearFlag) {
                nBits = INIT_BITS
                maxCode = (1 shl nBits) - 1
                clearFlag = false
            } else {
                nBits++
                maxCode = if (nBits == MAX_BITS) MAX_TABLE_SIZE else (1 shl nBits) - 1
            }
        }
    }

    private fun flushBits() {
        if (curBits > 0) {
            writeSubBlockByte((curAccum and 0xFF).toByte())
        }
        if (accumCount > 0) {
            out.write(accumCount)
            out.write(accum, 0, accumCount)
            accumCount = 0
        }
    }

    private fun writeSubBlockByte(b: Byte) {
        accum[accumCount++] = b
        if (accumCount >= 254) {
            out.write(accumCount)
            out.write(accum, 0, accumCount)
            accumCount = 0
        }
    }

    private fun writeShortLe(value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }

    /**
     * Fast Median-Cut quantizer sampling up to ~6,400 pixels per frame into a 256-color palette.
     */
    private fun quantizeMedianCut(argbPixels: IntArray): IntArray {
        val total = argbPixels.size
        val step = max(1, total / 6400)
        val samples = ArrayList<Int>(min(total, 6500))
        val seen555 = BooleanArray(32768)

        var idx = 0
        while (idx < total) {
            val px = argbPixels[idx]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val key = ((r and 0xF8) shl 7) or ((g and 0xF8) shl 2) or (b ushr 3)
            if (!seen555[key]) {
                seen555[key] = true
                samples.add(px and 0x00FFFFFF)
            }
            idx += step
        }

        if (samples.isEmpty()) {
            return IntArray(256)
        }
        if (samples.size <= 256) {
            return IntArray(256) { i -> if (i < samples.size) samples[i] else samples.last() }
        }

        val sampleArray = samples.toIntArray()
        val boxes = ArrayList<ColorBox>(256)
        boxes.add(createColorBox(sampleArray, 0, sampleArray.size))

        while (boxes.size < 256) {
            var bestIdx = -1
            var bestScore = -1
            for (i in boxes.indices) {
                val box = boxes[i]
                if (box.count >= 2 && box.maxRange > bestScore) {
                    bestScore = box.maxRange
                    bestIdx = i
                }
            }
            if (bestIdx < 0 || bestScore <= 0) break

            val target = boxes.removeAt(bestIdx)
            val start = target.start
            val end = start + target.count
            val channel = target.widestChannel
            for (k in start until end) {
                val c = sampleArray[k] and 0x00FFFFFF
                val chVal = channelValue(c, channel)
                sampleArray[k] = ((chVal shl 24) xor Int.MIN_VALUE) or c
            }
            sampleArray.sort(fromIndex = start, toIndex = end)
            for (k in start until end) {
                sampleArray[k] = sampleArray[k] and 0x00FFFFFF
            }

            val mid = start + target.count / 2
            boxes.add(createColorBox(sampleArray, start, mid))
            boxes.add(createColorBox(sampleArray, mid, end))
        }

        val palette = IntArray(256)
        for (i in boxes.indices) {
            if (i >= 256) break
            val box = boxes[i]
            var rSum = 0L
            var gSum = 0L
            var bSum = 0L
            for (k in box.start until (box.start + box.count)) {
                val c = sampleArray[k]
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            val n = box.count.coerceAtLeast(1)
            val r = (rSum / n).toInt() and 0xFF
            val g = (gSum / n).toInt() and 0xFF
            val b = (bSum / n).toInt() and 0xFF
            palette[i] = (r shl 16) or (g shl 8) or b
        }
        return palette
    }

    private fun mapPixelsToPalette(argbPixels: IntArray, palette: IntArray): ByteArray {
        val result = ByteArray(argbPixels.size)
        val lut = IntArray(32768) { -1 }

        val palR = IntArray(palette.size) { (palette[it] ushr 16) and 0xFF }
        val palG = IntArray(palette.size) { (palette[it] ushr 8) and 0xFF }
        val palB = IntArray(palette.size) { palette[it] and 0xFF }

        for (i in argbPixels.indices) {
            val px = argbPixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val key = ((r and 0xF8) shl 7) or ((g and 0xF8) shl 2) or (b ushr 3)

            var best = lut[key]
            if (best < 0) {
                var minDist = Int.MAX_VALUE
                best = 0
                for (p in palette.indices) {
                    val dr = r - palR[p]
                    val dg = g - palG[p]
                    val db = b - palB[p]
                    val dist = dr * dr + dg * dg + db * db
                    if (dist < minDist) {
                        minDist = dist
                        best = p
                        if (dist == 0) break
                    }
                }
                lut[key] = best
            }
            result[i] = best.toByte()
        }
        return result
    }

    private data class ColorBox(
        val start: Int,
        val count: Int,
        val widestChannel: Int,
        val maxRange: Int
    )

    private fun createColorBox(samples: IntArray, start: Int, end: Int): ColorBox {
        var minR = 255
        var maxR = 0
        var minG = 255
        var maxG = 0
        var minB = 255
        var maxB = 0
        for (i in start until end) {
            val c = samples[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            if (r < minR) minR = r
            if (r > maxR) maxR = r
            if (g < minG) minG = g
            if (g > maxG) maxG = g
            if (b < minB) minB = b
            if (b > maxB) maxB = b
        }
        val rangeR = maxR - minR
        val rangeG = maxG - minG
        val rangeB = maxB - minB
        val (channel, maxRange) = when {
            rangeG >= rangeR && rangeG >= rangeB -> 1 to rangeG
            rangeR >= rangeG && rangeR >= rangeB -> 0 to rangeR
            else -> 2 to rangeB
        }
        return ColorBox(
            start = start,
            count = end - start,
            widestChannel = channel,
            maxRange = maxRange
        )
    }

    private fun channelValue(rgb: Int, channel: Int): Int = when (channel) {
        0 -> (rgb ushr 16) and 0xFF
        1 -> (rgb ushr 8) and 0xFF
        else -> rgb and 0xFF
    }

    private companion object {
        const val MIN_CODE_SIZE = 8
        const val INIT_BITS = 9
        const val MAX_BITS = 12
        const val MAX_TABLE_SIZE = 4096
        const val CLEAR_CODE = 256
        const val EOF_CODE = 257
        const val FIRST_FREE = 258
        const val HSIZE = 5003

        val MASKS = intArrayOf(
            0x0000, 0x0001, 0x0003, 0x0007, 0x000F, 0x001F, 0x003F, 0x007F, 0x00FF,
            0x01FF, 0x03FF, 0x07FF, 0x0FFF, 0x1FFF, 0x3FFF, 0x7FFF, 0xFFFF
        )
    }
}
