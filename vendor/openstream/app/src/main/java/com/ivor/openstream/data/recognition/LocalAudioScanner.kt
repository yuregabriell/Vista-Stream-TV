package com.ivor.openstream.data.recognition

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import com.ivor.openstream.presentation.tv.TvDetect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder

/** Explicit offline-only analysis. Never attaches to the playback AudioSink, never runs on TV. */
object LocalAudioScanner {
    private val lock = kotlinx.coroutines.sync.Mutex()

    suspend fun scan(context: Context, url: String, startMs: Long = 0, endMs: Long = SCAN_LIMIT_MS): List<TimedHash> =
        withContext(Dispatchers.IO) {
            if (TvDetect.isTv(context)) return@withContext emptyList()
            val uri = Uri.parse(url)
            if (uri.scheme !in setOf("file", "content") || !lock.tryLock()) return@withContext emptyList()
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(context, uri, null)
                val track = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return@withContext emptyList()
                val format = extractor.getTrackFormat(track)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext emptyList()
                extractor.selectTrack(track)
                extractor.seekTo(startMs.coerceAtLeast(0L) * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val decoder = MediaCodec.createDecoderByType(mime)
                codec = decoder
                decoder.configure(format, null, null, 0)
                decoder.start()
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                var step = (rate / 8_000).coerceAtLeast(1)
                var effectiveRate = rate / step
                if (effectiveRate !in 4_000..24_000 || channels !in 1..8) return@withContext emptyList()
                var pcm = ShortArray(effectiveRate * 2)
                var count = 0
                var frameIndex = 0L
                var windowStart = 0L
                var outputPosition = -1L
                val result = ArrayList<TimedHash>(180)
                val deadline = SystemClock.elapsedRealtime() + 25_000L
                val until = minOf(endMs, startMs + SCAN_LIMIT_MS)
                while (SystemClock.elapsedRealtime() < deadline && result.size < 180) {
                    currentCoroutineContext().ensureActive()
                    if (!inputDone) {
                        val index = decoder.dequeueInputBuffer(5_000)
                        if (index >= 0) {
                            val buffer = decoder.getInputBuffer(index) ?: error("Audio input unavailable")
                            buffer.clear()
                            val time = extractor.sampleTime
                            val size = if (time < 0 || time / 1000 > until + 2_000) -1 else extractor.readSampleData(buffer, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(index, 0, size, time, 0)
                                extractor.advance()
                            }
                        }
                    }
                    when (val index = decoder.dequeueOutputBuffer(info, 5_000)) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val out = decoder.outputFormat
                            if (out.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                                out.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT) return@withContext emptyList()
                            rate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            step = (rate / 8_000).coerceAtLeast(1)
                            effectiveRate = rate / step
                            if (effectiveRate !in 4_000..24_000 || channels !in 1..8) return@withContext emptyList()
                            pcm = ShortArray(effectiveRate * 2); count = 0; frameIndex = 0
                            outputPosition = -1
                        }
                        else -> if (index >= 0) {
                            try {
                                val buffer = decoder.getOutputBuffer(index)
                                if (buffer != null && info.size > 0) {
                                    buffer.order(ByteOrder.nativeOrder())
                                    buffer.position(info.offset)
                                    buffer.limit(info.offset + info.size)
                                    var frame = 0L
                                    while (buffer.remaining() >= channels * 2) {
                                        var sum = 0
                                        repeat(channels) { sum += buffer.short.toInt() }
                                        val time = info.presentationTimeUs / 1000 + frame * 1000 / rate
                                        frame++
                                        if (time < startMs || time >= until) continue
                                        if (frameIndex++ % step != 0L) continue
                                        if (outputPosition >= 0 && time - outputPosition > 150) count = 0
                                        outputPosition = time
                                        if (count == 0) windowStart = time
                                        pcm[count++] = (sum / channels).toShort()
                                        if (count == pcm.size) {
                                            audioHash(pcm, effectiveRate)?.let { result.add(TimedHash(windowStart, it)) }
                                            count = 0
                                        }
                                    }
                                }
                            } finally { decoder.releaseOutputBuffer(index, false) }
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        }
                    }
                }
                result
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { emptyList() }
            finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
                lock.unlock()
            }
        }
}
