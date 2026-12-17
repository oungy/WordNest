package io.github.oungy.wordnest.ui.learning

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflinePronunciationVoiceTest {
    @Test
    fun skipsNetworkUninstalledAndNonEnglishVoicesEvenIfPreferred() {
        val british = voice("british", Locale.UK)
        val american = voice("american", Locale.US)
        val network = voice("network", Locale.US, requiresNetwork = true)
        val absent = voice("absent", Locale.US, features = setOf(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
        val chinese = voice("chinese", Locale.CHINA)
        val voices = setOf(british, american, network, absent, chinese)

        assertEquals(listOf(american, british), offlineEnglishVoices(voices, network.name))
        assertEquals(listOf(british, american), offlineEnglishVoices(voices, british.name))
        assertEquals(emptyList<Voice>(), offlineEnglishVoices(setOf(network, absent, chinese), absent.name))
    }

    @Test fun blocksOnlyTheBrokenLegacyEmulatorSynthesizer() {
        val abis = listOf("x86_64", "x86")
        val pico = "com.svox.pico"
        assertEquals(true, unsupportedSynth(26, "ranchu", abis, pico))
        assertEquals(false, unsupportedSynth(26, "ranchu", abis, "local.other"))
        assertEquals(false, unsupportedSynth(26, "phone", abis, pico))
        assertEquals(false, unsupportedSynth(26, "ranchu", listOf("arm64-v8a"), pico))
        assertEquals(false, unsupportedSynth(36, "ranchu", abis, pico))
    }

    private fun voice(
        name: String,
        locale: Locale,
        requiresNetwork: Boolean = false,
        features: Set<String> = emptySet(),
    ): Voice = Voice(name, locale, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, requiresNetwork, features)
}
