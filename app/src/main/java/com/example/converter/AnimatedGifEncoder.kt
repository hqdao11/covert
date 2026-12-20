package com.example.converter

import android.graphics.Bitmap
import java.io.IOException
import java.io.OutputStream
import kotlin.math.abs

/**
 * Pure-Kotlin Animated GIF89a encoder with NeuQuant 256-color quantization
 * and LZW compression. Produces universally playable looping GIF files.
 */
class AnimatedGifEncoder {
    private var width = 0
    private var height = 0
    private var repeat = 0 // 0 = loop forever, -1 = no loop
    private var delay = 10 // hundredths of a second
    private var started = false
    private var out: OutputStream? = null
    private var image: Bitmap? = null
    private var pixels: ByteArray? = null
    private var indexedPixels: ByteArray? = null
    private var colorDepth = 8
    private var colorTab: ByteArray? = null
    private val usedEntry = BooleanArray(256)
    private var palSize = 7
    private var firstFrame = true
    private var sizeSet = false
    private var sample = 10 // NeuQuant sampling factor (1..30)

    fun setDelay(ms: Int) {
        delay = (ms / 10).coerceAtLeast(2)
    }

    fun setRepeat(iter: Int) {
        if (iter >= 0) repeat = iter
    }

    fun setQuality(quality: Int) {
        sample = quality.coerceIn(1, 30)
    }

    fun setSize(w: Int, h: Int) {
        if (started && !firstFrame) return
        width = w.coerceAtLeast(1)
        height = h.coerceAtLeast(1)
        sizeSet = true
    }

    @Throws(IOException::class)
    fun start(os: OutputStream) {
        out = os
        writeString("GIF89a")
        started = true
        firstFrame = true
    }

    @Throws(IOException::class)
    fun addFrame(im: Bitmap): Boolean {
        if (!started) return false
        val targetW = if (sizeSet) width else im.width
        val targetH = if (sizeSet) height else im.height
        image = if (im.width != targetW || im.height != targetH) {
            Bitmap.createScaledBitmap(im, targetW, targetH, true)
        } else {
            im
        }
        width = targetW
        height = targetH

        getImagePixels()
        analyzePixels()
        if (firstFrame) {
            writeLSD()
            writePalette()
            if (repeat >= 0) {
                writeNetscapeExt()
            }
        }
        writeGraphicCtrlExt()
        writeImageDesc()
        if (!firstFrame) {
            writePalette()
        }
        writePixels()
        firstFrame = false
        if (image !== im) {
            image?.recycle()
        }
        image = null
        return true
    }

    @Throws(IOException::class)
    fun finish() {
        if (!started) return
        started = false
        out?.write(0x3b) // GIF trailer
        out?.flush()
        out = null
        pixels = null
        indexedPixels = null
        colorTab = null
        firstFrame = true
    }

    private fun getImagePixels() {
        val bmp = image ?: return
        val w = bmp.width
        val h = bmp.height
        val intPixels = IntArray(w * h)
        bmp.getPixels(intPixels, 0, w, 0, 0, w, h)
        val outBytes = ByteArray(w * h * 3)
        var pos = 0
        for (c in intPixels) {
            // BGR order for NeuQuant
            outBytes[pos++] = (c and 0xFF).toByte()
            outBytes[pos++] = ((c shr 8) and 0xFF).toByte()
            outBytes[pos++] = ((c shr 16) and 0xFF).toByte()
        }
        pixels = outBytes
    }

    private fun analyzePixels() {
        val px = pixels ?: return
        val len = px.size
        val nPix = len / 3
        indexedPixels = ByteArray(nPix)
        val nq = NeuQuant(px, len, sample)
        colorTab = nq.process()
        val tab = colorTab ?: return
        // Convert BGR palette to RGB
        var i = 0
        while (i < tab.size) {
            val temp = tab[i]
            tab[i] = tab[i + 2]
            tab[i + 2] = temp
            usedEntry[i / 3] = false
            i += 3
        }
        var k = 0
        val idxOut = indexedPixels ?: return
        for (p in 0 until nPix) {
            val b = px[k++].toInt() and 0xFF
            val g = px[k++].toInt() and 0xFF
            val r = px[k++].toInt() and 0xFF
            val index = nq.map(b, g, r)
            usedEntry[index] = true
            idxOut[p] = index.toByte()
        }
        pixels = null
        colorDepth = 8
        palSize = 7
    }

    @Throws(IOException::class)
    private fun writeGraphicCtrlExt() {
        val os = out ?: return
        os.write(0x21)
        os.write(0xf9)
        os.write(4)
        os.write(0) // packed: no transparency
        writeShort(delay)
        os.write(0) // transparent color index
        os.write(0) // block terminator
    }

    @Throws(IOException::class)
    private fun writeImageDesc() {
        val os = out ?: return
        os.write(0x2c)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        if (firstFrame) {
            os.write(0)
        } else {
            os.write(0x80 or palSize)
        }
    }

    @Throws(IOException::class)
    private fun writeLSD() {
        val os = out ?: return
        writeShort(width)
        writeShort(height)
        os.write(0x80 or 0x70 or palSize)
        os.write(0)
        os.write(0)
    }

    @Throws(IOException::class)
    private fun writeNetscapeExt() {
        val os = out ?: return
        os.write(0x21)
        os.write(0xff)
        os.write(11)
        writeString("NETSCAPE2.0")
        os.write(3)
        os.write(1)
        writeShort(repeat)
        os.write(0)
    }

    @Throws(IOException::class)
    private fun writePalette() {
        val os = out ?: return
        val tab = colorTab ?: return
        os.write(tab, 0, tab.size)
        val n = 3 * 256 - tab.size
        repeat(n.coerceAtLeast(0)) { os.write(0) }
    }

    @Throws(IOException::class)
    private fun writePixels() {
        val os = out ?: return
        val idx = indexedPixels ?: return
        val encoder = LZWEncoder(width, height, idx, colorDepth)
        encoder.encode(os)
    }

    @Throws(IOException::class)
    private fun writeShort(value: Int) {
        val os = out ?: return
        os.write(value and 0xff)
        os.write((value shr 8) and 0xff)
    }

    @Throws(IOException::class)
    private fun writeString(s: String) {
        val os = out ?: return
        for (c in s) os.write(c.code)
    }
}

/**
 * NeuQuant Neural-Net Quantization Algorithm (Anthony Dekker, 1994)
 * Compact pure-Kotlin port for crisp 256-color GIF palettes.
 */
private class NeuQuant(
    private val thePicture: ByteArray,
    private val lengthCount: Int,
    private var sampleFac: Int
) {
    private val netSize = 256
    private val prime1 = 499
    private val prime2 = 491
    private val prime3 = 487
    private val prime4 = 503
    private val minPictureBytes = 3 * prime4
    private val maxNetPos = netSize - 1
    private val netBiasShift = 4
    private val nCycles = 100
    private val intBiasShift = 16
    private val intBias = 1 shl intBiasShift
    private val gammaShift = 10
    private val betaShift = 10
    private val beta = intBias shr betaShift
    private val betaGamma = intBias shl (gammaShift - betaShift)
    private val initRad = netSize shr 3
    private val radiusBiasShift = 6
    private val radiusBias = 1 shl radiusBiasShift
    private val initRadius = initRad * radiusBias
    private val radiusDec = 30
    private val alphaBiasShift = 10
    private val initAlpha = 1 shl alphaBiasShift
    private val radBiasShift = 8
    private val radBias = 1 shl radBiasShift
    private val alphaRadBShift = alphaBiasShift + radBiasShift
    private val alphaRadBias = 1 shl alphaRadBShift

    private val network = Array(netSize) { IntArray(4) }
    private val netIndex = IntArray(256)
    private val bias = IntArray(netSize)
    private val freq = IntArray(netSize)
    private val radPower = IntArray(initRad)

    init {
        for (i in 0 until netSize) {
            val p = network[i]
            val v = (i shl (netBiasShift + 8)) / netSize
            p[0] = v
            p[1] = v
            p[2] = v
            freq[i] = intBias / netSize
            bias[i] = 0
        }
    }

    fun process(): ByteArray {
        learn()
        unbiasNet()
        inxBuild()
        return colorMap()
    }

    private fun colorMap(): ByteArray {
        val map = ByteArray(3 * netSize)
        val index = IntArray(netSize)
        for (i in 0 until netSize) index[network[i][3]] = i
        var k = 0
        for (i in 0 until netSize) {
            val j = index[i]
            map[k++] = network[j][0].toByte()
            map[k++] = network[j][1].toByte()
            map[k++] = network[j][2].toByte()
        }
        return map
    }

    private fun inxBuild() {
        var previousCol = 0
        var startPos = 0
        for (i in 0 until netSize) {
            val p = network[i]
            var smallPos = i
            var smallVal = p[1]
            for (j in i + 1 until netSize) {
                val q = network[j]
                if (q[1] < smallVal) {
                    smallPos = j
                    smallVal = q[1]
                }
            }
            val q = network[smallPos]
            if (i != smallPos) {
                var t = q[0]; q[0] = p[0]; p[0] = t
                t = q[1]; q[1] = p[1]; p[1] = t
                t = q[2]; q[2] = p[2]; p[2] = t
                t = q[3]; q[3] = p[3]; p[3] = t
            }
            if (smallVal != previousCol) {
                netIndex[previousCol] = (startPos + i) shr 1
                for (j in previousCol + 1 until smallVal) netIndex[j] = i
                previousCol = smallVal
                startPos = i
            }
        }
        netIndex[previousCol] = (startPos + maxNetPos) shr 1
        for (j in previousCol + 1 until 256) netIndex[j] = maxNetPos
    }

    private fun learn() {
        if (lengthCount < minPictureBytes) sampleFac = 1
        val alphaDec = 30 + ((sampleFac - 1) / 3)
        var pix = 0
        val lim = lengthCount
        val samplePixels = lengthCount / (3 * sampleFac)
        var delta = (samplePixels / nCycles).coerceAtLeast(1)
        var alpha = initAlpha
        var radius = initRadius
        var rad = radius shr radiusBiasShift
        if (rad <= 1) rad = 0
        for (i in 0 until rad) {
            radPower[i] = alpha * (((rad * rad - i * i) * radBias) / (rad * rad))
        }
        val step = when {
            lengthCount < minPictureBytes -> 3
            lengthCount % prime1 != 0 -> 3 * prime1
            lengthCount % prime2 != 0 -> 3 * prime2
            lengthCount % prime3 != 0 -> 3 * prime3
            else -> 3 * prime4
        }

        var i = 0
        while (i < samplePixels) {
            val b = (thePicture[pix].toInt() and 0xFF) shl netBiasShift
            val g = (thePicture[pix + 1].toInt() and 0xFF) shl netBiasShift
            val r = (thePicture[pix + 2].toInt() and 0xFF) shl netBiasShift
            val j = contest(b, g, r)
            alterSingle(alpha, j, b, g, r)
            if (rad != 0) alterNeigh(rad, j, b, g, r)
            pix += step
            if (pix >= lim) pix -= lengthCount
            i++
            if (delta == 0) delta = 1
            if (i % delta == 0) {
                alpha -= alpha / alphaDec
                radius -= radius / radiusDec
                rad = radius shr radiusBiasShift
                if (rad <= 1) rad = 0
                for (k in 0 until rad) {
                    radPower[k] = alpha * (((rad * rad - k * k) * radBias) / (rad * rad))
                }
            }
        }
    }

    fun map(b: Int, g: Int, r: Int): Int {
        var bestD = 1000
        var best = -1
        var i = netIndex[g]
        var j = i - 1
        while (i < netSize || j >= 0) {
            if (i < netSize) {
                val p = network[i]
                var dist = p[1] - g
                if (dist >= bestD) {
                    i = netSize
                } else {
                    i++
                    if (dist < 0) dist = -dist
                    var a = p[0] - b
                    if (a < 0) a = -a
                    dist += a
                    if (dist < bestD) {
                        a = p[2] - r
                        if (a < 0) a = -a
                        dist += a
                        if (dist < bestD) {
                            bestD = dist
                            best = p[3]
                        }
                    }
                }
            }
            if (j >= 0) {
                val p = network[j]
                var dist = g - p[1]
                if (dist >= bestD) {
                    j = -1
                } else {
                    j--
                    if (dist < 0) dist = -dist
                    var a = p[0] - b
                    if (a < 0) a = -a
                    dist += a
                    if (dist < bestD) {
                        a = p[2] - r
                        if (a < 0) a = -a
                        dist += a
                        if (dist < bestD) {
                            bestD = dist
                            best = p[3]
                        }
                    }
                }
            }
        }
        return best.coerceAtLeast(0)
    }

    private fun unbiasNet() {
        for (i in 0 until netSize) {
            network[i][0] = network[i][0] shr netBiasShift
            network[i][1] = network[i][1] shr netBiasShift
            network[i][2] = network[i][2] shr netBiasShift
            network[i][3] = i
        }
    }

    private fun alterNeigh(rad: Int, i: Int, b: Int, g: Int, r: Int) {
        val lo = (i - rad).coerceAtLeast(-1)
        val hi = (i + rad).coerceAtMost(netSize)
        var j = i + 1
        var k = i - 1
        var m = 1
        while (j < hi || k > lo) {
            val a = radPower[m++]
            if (j < hi) {
                val p = network[j++]
                p[0] -= (a * (p[0] - b)) / alphaRadBias
                p[1] -= (a * (p[1] - g)) / alphaRadBias
                p[2] -= (a * (p[2] - r)) / alphaRadBias
            }
            if (k > lo) {
                val p = network[k--]
                p[0] -= (a * (p[0] - b)) / alphaRadBias
                p[1] -= (a * (p[1] - g)) / alphaRadBias
                p[2] -= (a * (p[2] - r)) / alphaRadBias
            }
        }
    }

    private fun alterSingle(alpha: Int, i: Int, b: Int, g: Int, r: Int) {
        val n = network[i]
        n[0] -= (alpha * (n[0] - b)) / initAlpha
        n[1] -= (alpha * (n[1] - g)) / initAlpha
        n[2] -= (alpha * (n[2] - r)) / initAlpha
    }

    private fun contest(b: Int, g: Int, r: Int): Int {
        var bestD = Int.MAX_VALUE
        var bestBiasD = bestD
        var bestPos = -1
        var bestBiasPos = -1
        for (i in 0 until netSize) {
            val n = network[i]
            val dist = abs(n[0] - b) + abs(n[1] - g) + abs(n[2] - r)
            if (dist < bestD) {
                bestD = dist
                bestPos = i
            }
            val biasDist = dist - (bias[i] shr (intBiasShift - netBiasShift))
            if (biasDist < bestBiasD) {
                bestBiasD = biasDist
                bestBiasPos = i
            }
            val betaFreq = freq[i] shr betaShift
            freq[i] -= betaFreq
            bias[i] += betaFreq shl gammaShift
        }
        freq[bestPos] += beta
        bias[bestPos] -= betaGamma
        return bestBiasPos
    }
}

/**
 * Standard GIF LZW compression encoder (based on Kevin Weiner / Jef Poskanzer).
 */
private class LZWEncoder(
    private val imgW: Int,
    private val imgH: Int,
    private val pixAry: ByteArray,
    colorDepth: Int
) {
    private val initCodeSize = colorDepth.coerceAtLeast(2)
    private val eof = -1
    private val bits = 12
    private val hSize = 5003
    private var nBits = 0
    private val maxBits = bits
    private var maxCode = 0
    private val maxMaxCode = 1 shl bits
    private val hTab = IntArray(hSize)
    private val codeTab = IntArray(hSize)
    private var freeEnt = 0
    private var clearFlg = false
    private var gInitBits = 0
    private var clearCode = 0
    private var eofCode = 0
    private var curAccum = 0
    private var curBits = 0
    private val masks = intArrayOf(
        0x0000, 0x0001, 0x0003, 0x0007, 0x000F, 0x001F, 0x003F, 0x007F,
        0x00FF, 0x01FF, 0x03FF, 0x07FF, 0x0FFF, 0x1FFF, 0x3FFF, 0x7FFF, 0xFFFF
    )
    private var aCount = 0
    private val accum = ByteArray(256)
    private var remaining = 0
    private var curPixel = 0

    @Throws(IOException::class)
    fun encode(os: OutputStream) {
        os.write(initCodeSize)
        remaining = imgW * imgH
        curPixel = 0
        compress(initCodeSize + 1, os)
        os.write(0)
    }

    @Throws(IOException::class)
    private fun charOut(c: Byte, outs: OutputStream) {
        accum[aCount++] = c
        if (aCount >= 254) flushChar(outs)
    }

    @Throws(IOException::class)
    private fun clBlock(outs: OutputStream) {
        clHash()
        freeEnt = clearCode + 2
        clearFlg = true
        output(clearCode, outs)
    }

    private fun clHash() {
        hTab.fill(-1)
    }

    @Throws(IOException::class)
    private fun compress(initBits: Int, outs: OutputStream) {
        gInitBits = initBits
        clearFlg = false
        nBits = gInitBits
        maxCode = maxCodeFor(nBits)
        clearCode = 1 shl (initBits - 1)
        eofCode = clearCode + 1
        freeEnt = clearCode + 2
        aCount = 0
        var ent = nextPixel()
        var hShift = 0
        var fCode = hSize
        while (fCode < 65536) {
            hShift++
            fCode *= 2
        }
        hShift = 8 - hShift
        clHash()
        output(clearCode, outs)
        var c: Int
        outerLoop@ while (nextPixel().also { c = it } != eof) {
            fCode = (c shl maxBits) + ent
            var i = (c shl hShift) xor ent
            if (hTab[i] == fCode) {
                ent = codeTab[i]
                continue
            } else if (hTab[i] >= 0) {
                var disp = hSize - i
                if (i == 0) disp = 1
                do {
                    i -= disp
                    if (i < 0) i += hSize
                    if (hTab[i] == fCode) {
                        ent = codeTab[i]
                        continue@outerLoop
                    }
                } while (hTab[i] >= 0)
            }
            output(ent, outs)
            ent = c
            if (freeEnt < maxMaxCode) {
                codeTab[i] = freeEnt++
                hTab[i] = fCode
            } else {
                clBlock(outs)
            }
        }
        output(ent, outs)
        output(eofCode, outs)
    }

    @Throws(IOException::class)
    private fun flushChar(outs: OutputStream) {
        if (aCount > 0) {
            outs.write(aCount)
            outs.write(accum, 0, aCount)
            aCount = 0
        }
    }

    private fun maxCodeFor(bitsCount: Int): Int = (1 shl bitsCount) - 1

    private fun nextPixel(): Int {
        if (remaining == 0) return eof
        remaining--
        val pix = pixAry[curPixel++]
        return pix.toInt() and 0xff
    }

    @Throws(IOException::class)
    private fun output(code: Int, outs: OutputStream) {
        curAccum = curAccum and masks[curBits]
        curAccum = if (curBits > 0) curAccum or (code shl curBits) else code
        curBits += nBits
        while (curBits >= 8) {
            charOut((curAccum and 0xff).toByte(), outs)
            curAccum = curAccum shr 8
            curBits -= 8
        }
        if (freeEnt > maxCode || clearFlg) {
            if (clearFlg) {
                nBits = gInitBits
                maxCode = maxCodeFor(nBits)
                clearFlg = false
            } else {
                nBits++
                maxCode = if (nBits == maxBits) maxMaxCode else maxCodeFor(nBits)
            }
        }
        if (code == eofCode) {
            while (curBits > 0) {
                charOut((curAccum and 0xff).toByte(), outs)
                curAccum = curAccum shr 8
                curBits -= 8
            }
            flushChar(outs)
        }
    }
}
