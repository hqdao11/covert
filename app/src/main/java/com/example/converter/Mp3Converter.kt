package com.example.converter

import android.content.Context
import android.net.Uri
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.PsyModel
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.VbrMode
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import kotlinx.coroutines.ensureActive
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext

/**
 * Pure-Java/Kotlin MP3 encoder backed by de.sciss.jump3r.mp3.Lame
 * without any javax.sound.sampled dependency (safe for Android runtime).
 */
object Mp3Converter {

    private fun createWiredLame(): Pair<Lame, ID3Tag> {
        val lame = Lame()
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val rv = Reservoir()
        val tak = Takehiro()
        val psy = PsyModel()
        val mpg = MPGLib()
        val intf = Interface()
        val common = Common()

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        mpg.setModules(intf, common)
        intf.setModules(vbr, common)
        return lame to id3
    }

    suspend fun convertToMp3(
        context: Context,
        uri: Uri,
        bitrateKbps: Int,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        val tempPcm = File.createTempFile("mono_mp3_pcm_", ".raw", context.cacheDir)
        try {
            val decoded = BufferedOutputStream(FileOutputStream(tempPcm)).use { pcmOut ->
                AudioMediaConverter.decodeAudioToPcm(
                    context = context,
                    uri = uri,
                    onPcmChunk = { bytes, len, _, _ -> pcmOut.write(bytes, 0, len) },
                    onProgress = { p, _ ->
                        onProgress(p * 0.45f, "Đang giải mã luồng âm thanh…")
                    }
                )
            }
            if (decoded.totalBytes <= 0L) {
                throw IllegalStateException("Không tìm thấy dữ liệu âm thanh trong tệp này.")
            }

            val channels = decoded.channelCount.coerceIn(1, 2)
            val sampleRate = decoded.sampleRate.coerceIn(8000, 48000)

            val (lame, id3) = createWiredLame()
            val gfp = lame.lame_init()
            id3.id3tag_init(gfp)
            try {
                gfp.num_channels = channels
                gfp.in_samplerate = sampleRate
                gfp.out_samplerate = sampleRate
                gfp.brate = bitrateKbps
                gfp.VBR = VbrMode.vbr_off
                gfp.bWriteVbrTag = false
                gfp.mode = if (channels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
                gfp.quality = 5 // Balanced quality & speed on mobile CPU

                val initRes = lame.lame_init_params(gfp)
                if (initRes < 0) {
                    throw IllegalStateException("Không thể khởi tạo bộ mã hóa MP3 (mã $initRes).")
                }

                val samplesPerChunk = 1152 * 4
                val bytesPerFrame = channels * 2
                val pcmByteBuf = ByteArray(samplesPerChunk * bytesPerFrame)
                val leftBuf = IntArray(samplesPerChunk)
                val rightBuf = IntArray(samplesPerChunk)
                val mp3Buf = ByteArray((1.25 * samplesPerChunk + 7200).toInt())

                val totalBytes = decoded.totalBytes.coerceAtLeast(1L)
                var processedBytes = 0L
                var lastEmit = 0L

                BufferedOutputStream(FileOutputStream(outputFile)).use { mp3Out ->
                    tempPcm.inputStream().buffered().use { pcmIn ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val bytesRead = pcmIn.read(pcmByteBuf)
                            if (bytesRead <= 0) break

                            val frames = bytesRead / bytesPerFrame
                            if (frames <= 0) break

                            var bIdx = 0
                            if (channels == 1) {
                                for (i in 0 until frames) {
                                    val lo = pcmByteBuf[bIdx++].toInt() and 0xFF
                                    val hi = pcmByteBuf[bIdx++].toInt()
                                    val sample16 = (hi shl 8) or lo
                                    // Jump3r lame_encode_buffer_int divides by 65536
                                    val scaled = sample16 shl 16
                                    leftBuf[i] = scaled
                                    rightBuf[i] = scaled
                                }
                            } else {
                                for (i in 0 until frames) {
                                    val lLo = pcmByteBuf[bIdx++].toInt() and 0xFF
                                    val lHi = pcmByteBuf[bIdx++].toInt()
                                    val rLo = pcmByteBuf[bIdx++].toInt() and 0xFF
                                    val rHi = pcmByteBuf[bIdx++].toInt()
                                    leftBuf[i] = ((lHi shl 8) or lLo) shl 16
                                    rightBuf[i] = ((rHi shl 8) or rLo) shl 16
                                }
                            }

                            val encoded = lame.lame_encode_buffer_int(
                                gfp, leftBuf, rightBuf, frames, mp3Buf, 0, mp3Buf.size
                            )
                            if (encoded > 0) {
                                mp3Out.write(mp3Buf, 0, encoded)
                            } else if (encoded < 0) {
                                throw IllegalStateException("Lỗi mã hóa MP3 (mã $encoded).")
                            }

                            processedBytes += bytesRead
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 80L) {
                                val p = 0.45f + (processedBytes.toFloat() / totalBytes.toFloat()) * 0.52f
                                onProgress(p.coerceIn(0.45f, 0.97f), "Đang mã hóa MP3 (${bitrateKbps} kbps)…")
                                lastEmit = now
                            }
                        }
                    }

                    onProgress(0.98f, "Đang hoàn tất tệp MP3…")
                    val flushed = lame.lame_encode_flush(gfp, mp3Buf, 0, mp3Buf.size)
                    if (flushed > 0) {
                        mp3Out.write(mp3Buf, 0, flushed)
                    }
                    mp3Out.flush()
                }
            } finally {
                lame.lame_close(gfp)
            }
            onProgress(1.0f, "Hoàn tất")
        } finally {
            tempPcm.delete()
        }
    }
}
