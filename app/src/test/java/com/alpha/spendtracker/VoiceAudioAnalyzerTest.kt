package com.alpha.spendtracker

import com.alpha.spendtracker.util.VoiceAudioAnalyzer
import com.alpha.spendtracker.util.VoiceSignal
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAudioAnalyzerTest {

    @Test
    fun silenceAndRoomNoiseProduceZeroWave() {
        val analyzer = VoiceAudioAnalyzer()
        val noiseSamples = listOf(-2.0f, -1.5f, -0.8f, -1.9f, -1.2f, -0.5f, -1.7f, -1.0f)
        for (db in noiseSamples) {
            val signal = analyzer.onRmsChanged(db)
            assertEquals("Expected zero volume at $db dB", 0f, signal.volume, 0f)
            assertEquals("Expected zero pitch at $db dB", 0f, signal.pitch, 0f)
        }
    }

    @Test
    fun louderAmbientRoomFloorStillProducesZeroWave() {
        val analyzer = VoiceAudioAnalyzer()
        val ambientSamples = listOf(2.0f, 2.5f, 1.8f, 2.6f, 2.1f, 2.8f, 2.2f, 2.4f)
        for (db in ambientSamples) {
            val signal = analyzer.onRmsChanged(db)
            assertEquals("Expected zero volume at ambient $db dB", 0f, signal.volume, 0f)
            assertEquals("Expected zero pitch at ambient $db dB", 0f, signal.pitch, 0f)
        }
    }

    @Test
    fun speechOpensGateAndScalesWithVolume() {
        val analyzer = VoiceAudioAnalyzer()
        repeat(5) { analyzer.onRmsChanged(-1.5f) }

        val softSpeech = repeatFeed(analyzer, 3.0f, times = 4)
        val loudSpeech = repeatFeed(analyzer, 8.5f, times = 4)

        assertTrue("Soft speech should open gate (${softSpeech.volume})", softSpeech.volume > 0.1f)
        assertTrue(
            "Loud speech (${loudSpeech.volume}) should exceed soft speech (${softSpeech.volume})",
            loudSpeech.volume > softSpeech.volume
        )
        assertTrue("Pitch contour should be active while speaking", loudSpeech.pitch > 0.1f)
    }

    @Test
    fun returnToSilenceDecaysBackToExactZero() {
        val analyzer = VoiceAudioAnalyzer()
        repeat(4) { analyzer.onRmsChanged(-1.5f) }
        val active = repeatFeed(analyzer, 7.5f, times = 3)
        assertTrue(active.volume > 0.4f)

        val quiet = repeatFeed(analyzer, -1.5f, times = 12)
        assertEquals(0f, quiet.volume, 0f)
        assertEquals(0f, quiet.pitch, 0f)
    }

    @Test
    fun resetSpeechStateZeroesImmediately() {
        val analyzer = VoiceAudioAnalyzer()
        repeat(3) { analyzer.onRmsChanged(-1.0f) }
        val active = repeatFeed(analyzer, 8.0f, times = 3)
        assertTrue(active.volume > 0.4f)

        val reset = analyzer.resetSpeechState()
        assertEquals(0f, reset.volume, 0f)
        assertEquals(0f, reset.pitch, 0f)
    }

    @Test
    fun pcmPitchEstimationDistinguishesLowAndHighVoice() {
        val silent = ByteArray(1024)
        assertNull(VoiceAudioAnalyzer.estimateNormalizedPitchFromPcm16(silent))

        val lowPitch = VoiceAudioAnalyzer.estimateNormalizedPitchFromPcm16(sinePcm16(120.0))
        val highPitch = VoiceAudioAnalyzer.estimateNormalizedPitchFromPcm16(sinePcm16(320.0))

        assertNotNull(lowPitch)
        assertNotNull(highPitch)
        assertTrue(
            "High voice pitch ($highPitch) should exceed low voice pitch ($lowPitch)",
            highPitch!! > lowPitch!! + 0.25f
        )
    }

    @Test
    fun analyzerUsesFreshPcmPitchWhileSpeaking() {
        var nowMs = 1_000L
        val analyzer = VoiceAudioAnalyzer(timeProviderMs = { nowMs })
        repeat(4) { analyzer.onRmsChanged(-1.5f) }

        analyzer.onPcmBuffer(sinePcm16(110.0))
        val low = repeatFeed(analyzer, 6.0f, times = 6)

        nowMs += 50L
        analyzer.onPcmBuffer(sinePcm16(360.0))
        val high = repeatFeed(analyzer, 6.0f, times = 8)

        assertTrue(
            "Analyzer should track rising PCM pitch (low=${low.pitch}, high=${high.pitch})",
            high.pitch > low.pitch + 0.25f
        )
    }

    private fun repeatFeed(analyzer: VoiceAudioAnalyzer, db: Float, times: Int): VoiceSignal {
        var last = VoiceSignal()
        repeat(times) { last = analyzer.onRmsChanged(db) }
        return last
    }

    private fun sinePcm16(freqHz: Double, sampleRateHz: Int = 16_000, samples: Int = 512): ByteArray {
        val out = ByteArray(samples * 2)
        for (i in 0 until samples) {
            val value = (sin(2.0 * PI * freqHz * i / sampleRateHz) * 18_000.0).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i * 2] = (value and 0xFF).toByte()
            out[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }
        return out
    }
}
