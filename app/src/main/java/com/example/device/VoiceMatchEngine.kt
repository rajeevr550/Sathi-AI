package com.example.device

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "VoiceMatchEngine"
private const val SAMPLE_RATE = 16000
private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
private const val AUDIO_ENCODING = AudioFormat.ENCODING_PCM_16BIT
private const val PREFS_NAME = "saathi_voice_match_prefs"
private const val KEY_VOICEPRINT = "owner_voiceprint_vec"
private const val KEY_LOCK_SCREEN = "lock_screen_mode_enabled"
private const val KEY_VOICE_LOCK = "voice_match_lock_enabled"
private const val KEY_THRESHOLD = "voice_match_threshold"
private const val KEY_SAMPLES_COUNT = "voice_enrollment_samples"
private const val NUM_BANDS = 16
private const val FEATURE_DIM = NUM_BANDS + 6 // 16 log-spectral bands + centroid + flatness + ZCR + low/mid/high energy ratios

data class VoiceMatchState(
    val isEnrolled: Boolean = false,
    val enrolledSamples: Int = 0,
    val isVoiceLockEnabled: Boolean = false,
    val isLockScreenEnabled: Boolean = true,
    val thresholdPercent: Int = 72,
    val lastScorePercent: Int? = null,
    val lastMatched: Boolean? = null,
    val statusMessage: String = ""
)

data class VoiceVerifyResult(
    val matched: Boolean,
    val scorePercent: Int,
    val hasSpeech: Boolean,
    val message: String
)

/**
 * Lightweight, privacy-first, 100% on-device speaker verification engine.
 * Extracts a normalized 22-dimensional acoustic voiceprint from real 16kHz PCM speech
 * (16 DFT spectral bands across 80Hz–7kHz + spectral centroid + flatness + ZCR + band ratios)
 * and compares clips against the enrolled owner voiceprint using cosine similarity.
 *
 * Note: This provides personalized voice matching for assistant convenience,
 * not bank-grade or hardware biometric authentication.
 */
class VoiceMatchEngine(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var enrolledVector: FloatArray? = loadVector()
    private val pendingSamples = mutableListOf<FloatArray>()

    private val _state = MutableStateFlow(readInitialState())
    val state: StateFlow<VoiceMatchState> = _state.asStateFlow()

    private val _liveMicLevel = MutableStateFlow(0f)
    val liveMicLevel: StateFlow<Float> = _liveMicLevel.asStateFlow()

    private fun readInitialState(): VoiceMatchState {
        val enrolled = enrolledVector != null
        return VoiceMatchState(
            isEnrolled = enrolled,
            enrolledSamples = if (enrolled) prefs.getInt(KEY_SAMPLES_COUNT, 3) else 0,
            isVoiceLockEnabled = prefs.getBoolean(KEY_VOICE_LOCK, false) && enrolled,
            isLockScreenEnabled = prefs.getBoolean(KEY_LOCK_SCREEN, true),
            thresholdPercent = prefs.getInt(KEY_THRESHOLD, 72).coerceIn(55, 90)
        )
    }

    fun isLockScreenEnabled(): Boolean = prefs.getBoolean(KEY_LOCK_SCREEN, true)

    fun isVoiceLockActive(): Boolean =
        prefs.getBoolean(KEY_VOICE_LOCK, false) && enrolledVector != null

    fun setLockScreenEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_SCREEN, enabled).apply()
        _state.value = _state.value.copy(isLockScreenEnabled = enabled)
    }

    fun setVoiceLockEnabled(enabled: Boolean) {
        val effective = enabled && enrolledVector != null
        prefs.edit().putBoolean(KEY_VOICE_LOCK, effective).apply()
        _state.value = _state.value.copy(
            isVoiceLockEnabled = effective,
            statusMessage = if (enabled && enrolledVector == null) {
                "Pehle 3 baar apni awaaz enroll karein"
            } else if (effective) {
                "Voice Match Lock ON — sirf aapki awaaz par kaam karega"
            } else {
                "Voice Match Lock OFF"
            }
        )
    }

    fun setThresholdPercent(percent: Int) {
        val clamped = percent.coerceIn(55, 90)
        prefs.edit().putInt(KEY_THRESHOLD, clamped).apply()
        _state.value = _state.value.copy(thresholdPercent = clamped)
    }

    fun clearVoiceprint() {
        enrolledVector = null
        pendingSamples.clear()
        prefs.edit()
            .remove(KEY_VOICEPRINT)
            .putBoolean(KEY_VOICE_LOCK, false)
            .putInt(KEY_SAMPLES_COUNT, 0)
            .apply()
        _state.value = _state.value.copy(
            isEnrolled = false,
            enrolledSamples = 0,
            isVoiceLockEnabled = false,
            lastScorePercent = null,
            lastMatched = null,
            statusMessage = "Saved voiceprint delete ho gaya"
        )
    }

    /**
     * Records a short PCM sample (e.g. "Hey Saathi") for enrollment step 1..3.
     */
    suspend fun recordEnrollmentSample(durationMs: Long = 2200L): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val pcm = capturePcm(durationMs)
            if (pcm == null || pcm.isEmpty()) {
                return@withContext false to "Mic record nahi ho saka. Permission check karein."
            }
            val features = extractVoiceprint(pcm)
                ?: return@withContext false to "Awaaz bahut dheemi thi. Thoda paas se \"Hey Saathi\" bolein."

            if (pendingSamples.size >= 3) pendingSamples.clear()
            pendingSamples.add(features)

            if (pendingSamples.size < 3) {
                val count = pendingSamples.size
                _state.value = _state.value.copy(
                    enrolledSamples = count,
                    statusMessage = "Sample $count/3 saved! Dubara \"Hey Saathi\" bolein."
                )
                return@withContext true to "Sample $count/3 save ho gaya!"
            }

            // Average all 3 L2-normalized samples into the owner voiceprint centroid.
            val centroid = FloatArray(FEATURE_DIM)
            for (vec in pendingSamples) {
                for (i in 0 until FEATURE_DIM) centroid[i] += vec[i]
            }
            normalizeInPlace(centroid)
            enrolledVector = centroid
            saveVector(centroid)
            pendingSamples.clear()

            prefs.edit()
                .putInt(KEY_SAMPLES_COUNT, 3)
                .putBoolean(KEY_VOICE_LOCK, true)
                .apply()

            _state.value = _state.value.copy(
                isEnrolled = true,
                enrolledSamples = 3,
                isVoiceLockEnabled = true,
                lastScorePercent = 100,
                lastMatched = true,
                statusMessage = "Voice Match Ready! Ab sirf aapki awaaz par kaam karega."
            )
            true to "Voice enrolled! Voice Match Lock ON ho gaya."
        }

    /**
     * Records a short clip and verifies it against the enrolled owner voiceprint.
     */
    suspend fun recordAndVerify(durationMs: Long = 2100L): VoiceVerifyResult =
        withContext(Dispatchers.IO) {
            val target = enrolledVector
                ?: return@withContext VoiceVerifyResult(
                    matched = true,
                    scorePercent = 100,
                    hasSpeech = false,
                    message = "Voiceprint enrolled nahi hai."
                )

            val pcm = capturePcm(durationMs)
            if (pcm == null || pcm.isEmpty()) {
                return@withContext VoiceVerifyResult(
                    matched = false,
                    scorePercent = 0,
                    hasSpeech = false,
                    message = "Mic read failed."
                )
            }
            verifyPcm(pcm, target)
        }

    /**
     * Verifies an already-captured PCM buffer (used by the background lock-screen listener).
     */
    fun verifyPcm(pcm: ShortArray, targetOverride: FloatArray? = null): VoiceVerifyResult {
        val target = targetOverride ?: enrolledVector
            ?: return VoiceVerifyResult(true, 100, false, "No voiceprint enrolled")

        val features = extractVoiceprint(pcm)
            ?: return VoiceVerifyResult(
                matched = false,
                scorePercent = 0,
                hasSpeech = false,
                message = "Koi clear awaaz detect nahi hui."
            )

        val sim = cosineSimilarity(features, target).coerceIn(0f, 1f)
        // Map realistic same-speaker cosine range (0.55..0.99) cleanly into user-friendly 0..100%.
        val scorePct = ((sim - 0.35f) / 0.65f * 100f).toInt().coerceIn(0, 100)
        val threshold = _state.value.thresholdPercent
        val matched = scorePct >= threshold

        val msg = if (matched) {
            "Voice matched ($scorePct%)"
        } else {
            "Voice mismatch ($scorePct% < $threshold%) — blocked"
        }
        _state.value = _state.value.copy(
            lastScorePercent = scorePct,
            lastMatched = matched,
            statusMessage = msg
        )
        return VoiceVerifyResult(
            matched = matched,
            scorePercent = scorePct,
            hasSpeech = true,
            message = msg
        )
    }

    /**
     * Captures a single speech burst in the background and returns its raw PCM buffer,
     * or null if no speech occurred during the listen window or cancelled.
     */
    @SuppressLint("MissingPermission")
    fun captureNextSpeechBurst(
        shouldContinue: () -> Boolean,
        maxCaptureMs: Long = 2200L
    ): ShortArray? {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_ENCODING)
            .coerceAtLeast(2048)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_ENCODING,
                minBuf * 2
            )
        } catch (e: Exception) {
            Log.e(TAG, "AudioRecord creation failed", e)
            return null
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return null
        }

        val chunk = ShortArray(minBuf / 2)
        val maxSamples = ((maxCaptureMs / 1000f) * SAMPLE_RATE).toInt()
        val captured = ShortArray(maxSamples)
        var capturedLen = 0
        var speechStarted = false
        var silenceFrames = 0

        return try {
            recorder.startRecording()
            while (shouldContinue()) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read <= 0) continue

                val rms = computeRms(chunk, read)
                _liveMicLevel.value = (rms / 6000f).coerceIn(0f, 1f)

                if (!speechStarted) {
                    if (rms > 1100f) {
                        speechStarted = true
                        silenceFrames = 0
                        val copyLen = minOf(read, maxSamples - capturedLen)
                        System.arraycopy(chunk, 0, captured, capturedLen, copyLen)
                        capturedLen += copyLen
                    }
                } else {
                    val copyLen = minOf(read, maxSamples - capturedLen)
                    if (copyLen > 0) {
                        System.arraycopy(chunk, 0, captured, capturedLen, copyLen)
                        capturedLen += copyLen
                    }
                    if (rms < 650f) {
                        silenceFrames++
                    } else {
                        silenceFrames = 0
                    }
                    if (capturedLen >= maxSamples || (silenceFrames >= 6 && capturedLen > SAMPLE_RATE / 2)) {
                        break
                    }
                }
            }
            if (speechStarted && capturedLen > SAMPLE_RATE / 4) {
                captured.copyOf(capturedLen)
            } else null
        } catch (e: Exception) {
            Log.w(TAG, "Error capturing background speech burst", e)
            null
        } finally {
            _liveMicLevel.value = 0f
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
        }
    }

    @SuppressLint("MissingPermission")
    private fun capturePcm(durationMs: Long): ShortArray? {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_ENCODING)
            .coerceAtLeast(2048)
        val totalSamples = ((durationMs / 1000f) * SAMPLE_RATE).toInt()
        val buffer = ShortArray(totalSamples)
        var offset = 0

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_ENCODING,
                minBuf * 2
            )
        } catch (e: Exception) {
            Log.e(TAG, "AudioRecord init failed", e)
            return null
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return null
        }

        return try {
            recorder.startRecording()
            val temp = ShortArray(minBuf / 2)
            while (offset < totalSamples) {
                val read = recorder.read(temp, 0, minOf(temp.size, totalSamples - offset))
                if (read > 0) {
                    System.arraycopy(temp, 0, buffer, offset, read)
                    offset += read
                    _liveMicLevel.value = (computeRms(temp, read) / 5500f).coerceIn(0f, 1f)
                }
            }
            buffer.copyOf(offset)
        } catch (e: Exception) {
            Log.e(TAG, "Error recording PCM", e)
            null
        } finally {
            _liveMicLevel.value = 0f
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
        }
    }

    private fun extractVoiceprint(rawPcm: ShortArray): FloatArray? {
        // 1. Keep only voiced frames (simple adaptive energy VAD).
        val frameSize = 256
        val hop = 160
        if (rawPcm.size < frameSize * 4) return null

        var maxRms = 0f
        var p = 0
        while (p + frameSize <= rawPcm.size) {
            val r = computeRms(rawPcm, frameSize, p)
            if (r > maxRms) maxRms = r
            p += hop
        }
        if (maxRms < 450f) return null
        val vadThreshold = maxOf(300f, maxRms * 0.22f)

        val bandEdgesHz = floatArrayOf(
            80f, 150f, 230f, 330f, 450f, 600f, 780f, 1000f,
            1280f, 1620f, 2050f, 2580f, 3250f, 4050f, 5000f, 6100f, 7400f
        )

        val bandSums = DoubleArray(NUM_BANDS)
        var zcrSum = 0.0
        var centroidSum = 0.0
        var flatnessSum = 0.0
        var lowEnergySum = 0.0
        var midEnergySum = 0.0
        var highEnergySum = 0.0
        var voicedCount = 0

        // Compute compact DFT magnitudes at band centers for each voiced frame.
        val halfN = frameSize / 2
        val window = DoubleArray(frameSize) { i -> 0.54 - 0.46 * cos(2.0 * PI * i / (frameSize - 1)) }

        p = 0
        while (p + frameSize <= rawPcm.size) {
            val rms = computeRms(rawPcm, frameSize, p)
            if (rms >= vadThreshold) {
                // Pre-emphasis filter for crisp formant representation
                val frame = DoubleArray(frameSize)
                var zcr = 0
                for (i in 0 until frameSize) {
                    val cur = rawPcm[p + i].toDouble() / 32768.0
                    val prev = if (i > 0) rawPcm[p + i - 1].toDouble() / 32768.0 else 0.0
                    frame[i] = (cur - 0.95 * prev) * window[i]
                    if (i > 0 && ((rawPcm[p + i] >= 0) != (rawPcm[p + i - 1] >= 0))) zcr++
                }
                zcrSum += zcr.toDouble() / frameSize

                // Evaluate DFT power at each sub-band center frequency
                val bandPower = DoubleArray(NUM_BANDS)
                var weightedFreq = 0.0
                var totalMag = 1e-9
                var logSum = 0.0
                for (b in 0 until NUM_BANDS) {
                    val centerHz = 0.5 * (bandEdgesHz[b] + bandEdgesHz[b + 1])
                    val k = ((centerHz * frameSize) / SAMPLE_RATE).coerceIn(1.0, halfN - 1.0)
                    var re = 0.0
                    var im = 0.0
                    val omega = 2.0 * PI * k / frameSize
                    for (n in 0 until frameSize) {
                        val angle = omega * n
                        re += frame[n] * cos(angle)
                        im -= frame[n] * sin(angle)
                    }
                    val mag = sqrt(re * re + im * im) + 1e-6
                    bandPower[b] = mag
                    bandSums[b] += ln(mag + 1e-4)
                    weightedFreq += centerHz * mag
                    totalMag += mag
                    logSum += ln(mag)
                }
                val centroidNorm = (weightedFreq / totalMag) / 4000.0
                val arithMean = totalMag / NUM_BANDS
                val geoMean = kotlin.math.exp(logSum / NUM_BANDS)
                val flatness = (geoMean / (arithMean + 1e-9)).coerceIn(0.0, 1.0)

                centroidSum += centroidNorm
                flatnessSum += flatness
                val low = (0..4).sumOf { bandPower[it] }
                val mid = (5..10).sumOf { bandPower[it] }
                val high = (11..15).sumOf { bandPower[it] }
                val bandAll = low + mid + high + 1e-9
                lowEnergySum += low / bandAll
                midEnergySum += mid / bandAll
                highEnergySum += high / bandAll
                voicedCount++
            }
            p += hop * 2
        }

        if (voicedCount < 4) return null

        val features = FloatArray(FEATURE_DIM)
        val bandMean = bandSums.average() / voicedCount
        for (b in 0 until NUM_BANDS) {
            // Mean-subtract log energies so overall mic volume doesn't skew speaker match
            features[b] = ((bandSums[b] / voicedCount) - bandMean).toFloat()
        }
        features[NUM_BANDS] = (centroidSum / voicedCount).toFloat()
        features[NUM_BANDS + 1] = (flatnessSum / voicedCount).toFloat()
        features[NUM_BANDS + 2] = (zcrSum / voicedCount * 2.5).toFloat()
        features[NUM_BANDS + 3] = (lowEnergySum / voicedCount).toFloat()
        features[NUM_BANDS + 4] = (midEnergySum / voicedCount).toFloat()
        features[NUM_BANDS + 5] = (highEnergySum / voicedCount).toFloat()

        normalizeInPlace(features)
        return features
    }

    private fun computeRms(data: ShortArray, length: Int, offset: Int = 0): Float {
        if (length <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until length) {
            val v = data[offset + i].toDouble()
            sumSq += v * v
        }
        return sqrt(sumSq / length).toFloat()
    }

    private fun normalizeInPlace(vec: FloatArray) {
        var sumSq = 0.0
        for (v in vec) sumSq += v * v
        val norm = sqrt(sumSq).toFloat()
        if (norm > 1e-6f) {
            for (i in vec.indices) vec[i] /= norm
        }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var magA = 0f
        var magB = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            magA += a[i] * a[i]
            magB += b[i] * b[i]
        }
        val denom = sqrt(magA) * sqrt(magB)
        return if (denom > 1e-6f) dot / denom else 0f
    }

    private fun saveVector(vec: FloatArray) {
        val arr = JSONArray()
        for (v in vec) arr.put(v.toDouble())
        prefs.edit().putString(KEY_VOICEPRINT, arr.toString()).apply()
    }

    private fun loadVector(): FloatArray? {
        val raw = prefs.getString(KEY_VOICEPRINT, null) ?: return null
        return try {
            val arr = JSONArray(raw)
            if (arr.length() != FEATURE_DIM) return null
            FloatArray(FEATURE_DIM) { i -> arr.getDouble(i).toFloat() }
        } catch (_: Exception) {
            null
        }
    }
}
