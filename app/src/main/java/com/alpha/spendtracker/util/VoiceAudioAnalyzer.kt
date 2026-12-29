package com.alpha.spendtracker.util

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Instantaneous live microphone reading emitted to the voice wave UI.
 *
 * @param volume Gated, normalized speech loudness in `0f..1f` (`0f` during silence/room noise).
 * @param pitch Normalized vocal pitch / inflection in `0f..1f` (`0f` during silence).
 */
data class VoiceSignal(
    val volume: Float = 0f,
    val pitch: Float = 0f
)

/**
 * Pure-Kotlin adaptive noise gate, volume normalizer, and pitch estimator for
 * [android.speech.SpeechRecognizer] callbacks.
 *
 * - Keeps [VoiceSignal.volume] at exact `0f` during silence and steady ambient noise by tracking
 *   an adaptive dB noise floor with hysteresis.
 * - Uses normalized autocorrelation on 16-bit PCM buffers when an engine supplies
 *   `onBufferReceived` to estimate real fundamental pitch (75–420 Hz on a perceptual log scale).
 * - Falls back to a gated vocal-dynamics contour (energy + rate of dB change) while speaking when
 *   the platform recognizer does not deliver raw PCM frames.
 */
class VoiceAudioAnalyzer(
    private val timeProviderMs: () -> Long = { System.currentTimeMillis() }
) {
    private var hasNoiseFloor = false
    private var noiseFloorDb = 0f
    private var gateOpen = false

    private var hasPrevRms = false
    private var prevRmsDb = 0f

    private var smoothVolume = 0f
    private var smoothPitch = 0f

    @Volatile
    private var lastPcmPitch: Float = -1f

    @Volatile
    private var lastPcmTimestampMs: Long = 0L

    /** Feeds a new RMS reading (in dB) from `RecognitionListener.onRmsChanged`. */
    fun onRmsChanged(rmsdB: Float): VoiceSignal {
        if (!rmsdB.isFinite()) return VoiceSignal(volume = smoothVolume, pitch = smoothPitch)

        if (!hasNoiseFloor) {
            noiseFloorDb = rmsdB.coerceAtMost(MAX_INITIAL_FLOOR_DB)
            hasNoiseFloor = true
            prevRmsDb = rmsdB
            hasPrevRms = true
        }

        val openThreshold = noiseFloorDb + OPEN_MARGIN_DB
        val closeThreshold = noiseFloorDb + CLOSE_MARGIN_DB

        val wasOpen = gateOpen
        gateOpen = if (wasOpen) {
            rmsdB >= closeThreshold
        } else {
            rmsdB >= openThreshold
        }

        // Adapt noise floor quickly downward on quieter samples, and gently upward only when
        // the gate is closed so steady background hum (e.g., fan/AC) is absorbed without muting speech.
        noiseFloorDb = when {
            rmsdB < noiseFloorDb -> lerp(noiseFloorDb, rmsdB, FLOOR_DOWN_ALPHA)
            !gateOpen -> lerp(noiseFloorDb, rmsdB, FLOOR_UP_ALPHA)
            else -> noiseFloorDb
        }

        val targetVolume = if (!gateOpen) {
            0f
        } else if (rmsdB >= openThreshold) {
            val raw = ((rmsdB - openThreshold) / DYNAMIC_RANGE_DB).coerceIn(0f, 1f)
            // Soft perceptual shaping keeps quiet speech distinguishable from shouts.
            (0.14f + 0.86f * raw.pow(0.88f)).coerceIn(0f, 1f)
        } else {
            // Inside the hysteresis band: taper smoothly to zero to avoid abrupt pops.
            val band = ((rmsdB - closeThreshold) / (OPEN_MARGIN_DB - CLOSE_MARGIN_DB)).coerceIn(0f, 1f)
            band * 0.14f
        }

        val volAlpha = if (targetVolume > smoothVolume) VOL_ATTACK_ALPHA else VOL_RELEASE_ALPHA
        smoothVolume = lerp(smoothVolume, targetVolume, volAlpha)
        if (!gateOpen && smoothVolume < SILENCE_SNAP_EPS) {
            smoothVolume = 0f
        }

        val rmsDelta = if (hasPrevRms) abs(rmsdB - prevRmsDb) else 0f
        prevRmsDb = rmsdB
        hasPrevRms = true

        val targetPitch = if (smoothVolume <= 0f) {
            0f
        } else {
            val now = timeProviderMs()
            val pcmPitch = lastPcmPitch
            if (pcmPitch >= 0f && now - lastPcmTimestampMs <= PCM_PITCH_STALE_MS) {
                pcmPitch
            } else {
                // Blend loudness contour with instantaneous RMS inflection speed.
                val deltaNorm = (rmsDelta / PITCH_DELTA_FULL_SCALE_DB).coerceIn(0f, 1f)
                (targetVolume * 0.52f + deltaNorm * 0.48f).coerceIn(0f, 1f)
            }
        }

        val pitchAlpha = if (targetPitch > smoothPitch) PITCH_ATTACK_ALPHA else PITCH_RELEASE_ALPHA
        smoothPitch = lerp(smoothPitch, targetPitch, pitchAlpha)
        if (smoothVolume <= 0f) {
            smoothPitch = 0f
        }

        return VoiceSignal(volume = smoothVolume, pitch = smoothPitch)
    }

    /**
     * Feeds a raw 16-bit little-endian mono PCM chunk from `RecognitionListener.onBufferReceived`
     * (when provided by the platform engine). Safely ignored if empty or unvoiced.
     */
    fun onPcmBuffer(buffer: ByteArray?, sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ) {
        val estimated = estimateNormalizedPitchFromPcm16(buffer, sampleRateHz) ?: return
        lastPcmPitch = estimated
        lastPcmTimestampMs = timeProviderMs()
    }

    /** Immediately zeroes live speech output (e.g., on `onEndOfSpeech`, pause, error, or stop). */
    fun resetSpeechState(): VoiceSignal {
        gateOpen = false
        smoothVolume = 0f
        smoothPitch = 0f
        hasPrevRms = false
        lastPcmPitch = -1f
        lastPcmTimestampMs = 0L
        return VoiceSignal()
    }

    /** Full reset for a brand-new microphone session. */
    fun resetAll() {
        hasNoiseFloor = false
        noiseFloorDb = 0f
        resetSpeechState()
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    companion object {
        private const val DEFAULT_SAMPLE_RATE_HZ = 16_000
        private const val MAX_INITIAL_FLOOR_DB = 3.0f
        private const val OPEN_MARGIN_DB = 2.0f
        private const val CLOSE_MARGIN_DB = 1.2f
        private const val DYNAMIC_RANGE_DB = 7.5f

        private const val FLOOR_DOWN_ALPHA = 0.55f
        private const val FLOOR_UP_ALPHA = 0.08f

        private const val VOL_ATTACK_ALPHA = 0.68f
        private const val VOL_RELEASE_ALPHA = 0.42f
        private const val PITCH_ATTACK_ALPHA = 0.45f
        private const val PITCH_RELEASE_ALPHA = 0.25f
        private const val PITCH_DELTA_FULL_SCALE_DB = 4.5f
        private const val SILENCE_SNAP_EPS = 0.02f

        private const val PCM_PITCH_STALE_MS = 280L
        private const val MIN_VOICE_HZ = 75f
        private const val MAX_VOICE_HZ = 420f
        private const val MIN_PCM_RMS = 0.008
        private const val MIN_AUTOCORR_PEAK = 0.45
        private const val MAX_ANALYSIS_SAMPLES = 512

        /**
         * Estimates normalized human vocal pitch in `0f..1f` (log scale over 75–420 Hz) from a
         * 16-bit little-endian mono PCM chunk using normalized autocorrelation.
         * Returns `null` if the chunk is too short, silent, or unvoiced.
         */
        fun estimateNormalizedPitchFromPcm16(
            buffer: ByteArray?,
            sampleRateHz: Int = DEFAULT_SAMPLE_RATE_HZ
        ): Float? {
            if (buffer == null || buffer.size < 128 || sampleRateHz <= 0) return null
            val totalSamples = buffer.size / 2
            val count = minOf(totalSamples, MAX_ANALYSIS_SAMPLES)
            val startSample = totalSamples - count

            val samples = FloatArray(count)
            var sumSq = 0.0
            for (i in 0 until count) {
                val byteIdx = (startSample + i) * 2
                val lo = buffer[byteIdx].toInt() and 0xFF
                val hi = buffer[byteIdx + 1].toInt()
                val sample = ((hi shl 8) or lo).toShort() / 32768f
                samples[i] = sample
                sumSq += (sample * sample).toDouble()
            }

            val rms = sqrt(sumSq / count)
            if (rms < MIN_PCM_RMS) return null

            val minLag = (sampleRateHz / MAX_VOICE_HZ).toInt().coerceAtLeast(1)
            val maxLag = (sampleRateHz / MIN_VOICE_HZ).toInt().coerceAtMost(count / 2)
            if (maxLag <= minLag) return null

            var bestLag = -1
            var bestCorr = 0.0
            for (lag in minLag..maxLag) {
                var num = 0.0
                var denA = 0.0
                var denB = 0.0
                val limit = count - lag
                for (i in 0 until limit) {
                    val a = samples[i].toDouble()
                    val b = samples[i + lag].toDouble()
                    num += a * b
                    denA += a * a
                    denB += b * b
                }
                val denom = sqrt(denA * denB)
                val corr = if (denom > 1e-9) num / denom else 0.0
                if (corr > bestCorr) {
                    bestCorr = corr
                    bestLag = lag
                }
            }

            if (bestLag <= 0 || bestCorr < MIN_AUTOCORR_PEAK) return null
            val freqHz = sampleRateHz.toFloat() / bestLag.toFloat()
            val clamped = freqHz.coerceIn(MIN_VOICE_HZ, MAX_VOICE_HZ)
            return (ln(clamped / MIN_VOICE_HZ) / ln(MAX_VOICE_HZ / MIN_VOICE_HZ)).coerceIn(0f, 1f)
        }
    }
}
