package com.example

import com.example.converter.BmpEncoder
import com.example.model.MediaCategory
import com.example.model.OutputFormat
import com.example.util.FileUtils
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class ConverterUnitTest {

    @Test
    fun jump3r_encodesValidMp3FramesFromPcm() {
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

        val gfp = lame.lame_init()
        id3.id3tag_init(gfp)
        val sampleRate = 44100
        gfp.num_channels = 2
        gfp.in_samplerate = sampleRate
        gfp.out_samplerate = sampleRate
        gfp.brate = 128
        gfp.VBR = VbrMode.vbr_off
        gfp.bWriteVbrTag = false
        gfp.mode = MPEGMode.JOINT_STEREO
        gfp.quality = 5

        val initRes = lame.lame_init_params(gfp)
        assertTrue("lame_init_params failed: $initRes", initRes >= 0)

        val frames = 1152 * 10
        val left = IntArray(frames)
        val right = IntArray(frames)
        for (i in 0 until frames) {
            val s = (sin(2.0 * Math.PI * 440.0 * i / sampleRate) * 16000.0).toInt()
            left[i] = s shl 16
            right[i] = s shl 16
        }
        val mp3Buf = ByteArray((1.25 * frames + 7200).toInt())
        val out = java.io.ByteArrayOutputStream()
        val enc = lame.lame_encode_buffer_int(gfp, left, right, frames, mp3Buf, 0, mp3Buf.size)
        assertTrue("encode returned $enc", enc >= 0)
        if (enc > 0) out.write(mp3Buf, 0, enc)
        val flushed = lame.lame_encode_flush(gfp, mp3Buf, 0, mp3Buf.size)
        if (flushed > 0) out.write(mp3Buf, 0, flushed)
        lame.lame_close(gfp)

        val mp3Bytes = out.toByteArray()
        assertTrue("Expected non-empty MP3 output, got ${mp3Bytes.size}", mp3Bytes.size > 1000)
        // Check MPEG frame sync header (11 set bits: 0xFF 0xE0+)
        val b0 = mp3Bytes[0].toInt() and 0xFF
        val b1 = mp3Bytes[1].toInt() and 0xFF
        assertEquals(0xFF, b0)
        assertTrue("Invalid MP3 sync word second byte: $b1", (b1 and 0xE0) == 0xE0)
    }

    @Test
    fun formatMatrix_and_helpers_workCorrectly() {
        val mp4Targets = OutputFormat.forSource(MediaCategory.VIDEO, "MP4", false)
        assertTrue(OutputFormat.MP3 in mp4Targets)
        assertTrue(OutputFormat.GIF in mp4Targets)
        assertTrue(OutputFormat.WAV in mp4Targets)

        val pngTargets = OutputFormat.forSource(MediaCategory.IMAGE, "PNG", false)
        assertTrue(OutputFormat.JPG in pngTargets)
        assertTrue(OutputFormat.PNG !in pngTargets)

        assertEquals("01:05", FileUtils.formatDuration(65_000L))
        assertEquals("-50%", FileUtils.formatSizeDeltaPercent(2000L, 1000L))
        assertEquals("my_file_1", FileUtils.sanitizeFileName("my:file/1"))
    }
}
