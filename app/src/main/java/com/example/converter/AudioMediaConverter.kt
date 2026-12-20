package com.example.converter

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

data class DecodedPcmResult(
    val sampleRate: Int,
    val channelCount: Int,
    val totalBytes: Long
)

object AudioMediaConverter {

    private const val TIMEOUT_US = 10_000L

    /**
     * Decodes the first audio track of any supported video/audio URI into raw 16-bit signed LE PCM.
     */
    suspend fun decodeAudioToPcm(
        context: Context,
        uri: Uri,
        onPcmChunk: (bytes: ByteArray, length: Int, sampleRate: Int, channels: Int) -> Unit,
        onProgress: (Float, String) -> Unit
    ): DecodedPcmResult {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val trackIndex = findAudioTrackIndex(extractor)
                ?: throw IllegalStateException("Tệp này không chứa luồng âm thanh.")
            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("Không xác định được định dạng âm thanh.")
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else 1L

            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var totalBytes = 0L
            var lastProgressEmit = 0L

            while (!outputDone) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(
                                inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime.coerceAtLeast(0L)
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = decoder.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.get(chunk)
                            onPcmChunk(chunk, chunk.size, sampleRate, channelCount)
                            totalBytes += chunk.size
                        }
                        decoder.releaseOutputBuffer(outIdx, false)

                        val now = System.currentTimeMillis()
                        if (now - lastProgressEmit > 80L) {
                            val p = (bufferInfo.presentationTimeUs.toFloat() / durationUs.toFloat())
                                .coerceIn(0f, 0.98f)
                            onProgress(p, "Đang giải mã & chuyển đổi âm thanh…")
                            lastProgressEmit = now
                        }

                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            return DecodedPcmResult(sampleRate, channelCount, totalBytes)
        } finally {
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    /**
     * Converts audio track from video or audio file into 16-bit PCM RIFF WAVE (.wav).
     */
    suspend fun convertToWav(
        context: Context,
        uri: Uri,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        val raf = RandomAccessFile(outputFile, "rw")
        try {
            // Reserve 44-byte WAV header
            raf.setLength(0L)
            raf.write(ByteArray(44))

            val decoded = decodeAudioToPcm(
                context = context,
                uri = uri,
                onPcmChunk = { bytes, length, _, _ ->
                    raf.write(bytes, 0, length)
                },
                onProgress = { p, _ ->
                    onProgress(p * 0.96f, "Đang ghi dữ liệu WAV…")
                }
            )
            // Patch WAV header
            val header = buildWavHeader(
                pcmDataSize = decoded.totalBytes,
                sampleRate = decoded.sampleRate,
                channels = decoded.channelCount,
                bitsPerSample = 16
            )
            raf.seek(0L)
            raf.write(header)
        } finally {
            raf.close()
        }
        onProgress(1.0f, "Hoàn tất")
    }

    /**
     * Extracts audio track as M4A (AAC). Uses lossless direct remux when source is already AAC,
     * otherwise decodes to PCM and encodes to AAC with MediaCodec.
     */
    suspend fun convertToM4a(
        context: Context,
        uri: Uri,
        bitrateKbps: Int,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        val extractor = MediaExtractor()
        val isAac = try {
            extractor.setDataSource(context, uri, null)
            val idx = findAudioTrackIndex(extractor)
                ?: throw IllegalStateException("Tệp này không chứa luồng âm thanh.")
            val mime = extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)
            mime == MediaFormat.MIMETYPE_AUDIO_AAC
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }

        if (isAac) {
            remuxAacToM4a(context, uri, outputFile, onProgress)
        } else {
            reencodeToM4a(context, uri, bitrateKbps, outputFile, onProgress)
        }
    }

    private suspend fun remuxAacToM4a(
        context: Context,
        uri: Uri,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, uri, null)
            val trackIndex = findAudioTrackIndex(extractor)
                ?: throw IllegalStateException("Không tìm thấy luồng âm thanh.")
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else 1L

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrack = muxer.addTrack(format)
            muxer.start()

            val bufSize = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(64 * 1024)
            } else 256 * 1024
            val buffer = ByteBuffer.allocateDirect(bufSize)
            val info = MediaCodec.BufferInfo()
            var lastProgressEmit = 0L

            while (true) {
                coroutineContext.ensureActive()
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(muxTrack, buffer, info)
                val now = System.currentTimeMillis()
                if (now - lastProgressEmit >= 60L) {
                    val p = (info.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.98f)
                    onProgress(p, "Đang trích xuất AAC nhanh…")
                    lastProgressEmit = now
                }
                extractor.advance()
            }
            onProgress(1.0f, "Hoàn tất")
        } finally {
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private suspend fun reencodeToM4a(
        context: Context,
        uri: Uri,
        bitrateKbps: Int,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        val tempPcm = File.createTempFile("mono_pcm_", ".raw", context.cacheDir)
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        try {
            val pcmOut = tempPcm.outputStream().buffered()
            val decoded = pcmOut.use { out ->
                decodeAudioToPcm(
                    context = context,
                    uri = uri,
                    onPcmChunk = { bytes, len, _, _ -> out.write(bytes, 0, len) },
                    onProgress = { p, _ -> onProgress(p * 0.5f, "Đang giải mã âm thanh…") }
                )
            }
            val channels = decoded.channelCount.coerceIn(1, 2)
            val sampleRate = decoded.sampleRate.coerceIn(8000, 48000)

            val outFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channels
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps * 1000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(outFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxTrackIndex = -1
            var muxerStarted = false

            val info = MediaCodec.BufferInfo()
            val bytesPerSampleFrame = channels * 2
            val totalSamples = decoded.totalBytes / bytesPerSampleFrame
            var readSamples = 0L
            var inputDone = false
            var outputDone = false
            val readChunk = ByteArray(4096)

            tempPcm.inputStream().buffered().use { pcmIn ->
                while (!outputDone) {
                    coroutineContext.ensureActive()
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx) ?: continue
                            inBuf.clear()
                            val toRead = minOf(inBuf.remaining(), readChunk.size)
                            val read = pcmIn.read(readChunk, 0, toRead)
                            if (read <= 0) {
                                encoder.queueInputBuffer(
                                    inIdx, 0, 0,
                                    (readSamples * 1_000_000L) / sampleRate,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                val ptsUs = (readSamples * 1_000_000L) / sampleRate
                                readSamples += read / bytesPerSampleFrame
                                inBuf.put(readChunk, 0, read)
                                encoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                            }
                        }
                    }

                    val outIdx = encoder.dequeueOutputBuffer(info, TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            muxTrackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIdx)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                info.size = 0
                            }
                            if (info.size > 0 && muxerStarted && outBuf != null) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                muxer.writeSampleData(muxTrackIndex, outBuf, info)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if (totalSamples > 0) {
                                val p = 0.5f + (readSamples.toFloat() / totalSamples.toFloat()) * 0.48f
                                onProgress(p.coerceIn(0.5f, 0.98f), "Đang mã hóa M4A (AAC)…")
                            }
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }
            onProgress(1.0f, "Hoàn tất")
        } finally {
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            tempPcm.delete()
        }
    }

    private fun findAudioTrackIndex(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return null
    }

    private fun buildWavHeader(
        pcmDataSize: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val buf = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt((pcmDataSize + 36).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16) // PCM chunk size
        buf.putShort(1) // AudioFormat = PCM
        buf.putShort(channels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(byteRate)
        buf.putShort(blockAlign)
        buf.putShort(bitsPerSample.toShort())
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(pcmDataSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        return buf.array()
    }
}
