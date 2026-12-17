package io.github.oungy.wordnest

import android.content.Intent
import io.github.oungy.wordnest.domain.reading.ReceivedText
import io.github.oungy.wordnest.domain.reading.classifyReceived

// A separate instance keeps another app's selection out of an existing study session.
// Never return processed text or replace a selection in the source application.
class PickupActivity : MainActivity() {
    internal fun sharedContent(): ReceivedText {
        val key = when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> Intent.EXTRA_PROCESS_TEXT
            Intent.ACTION_SEND -> Intent.EXTRA_TEXT
            else -> return ReceivedText.Unsupported
        }
        if (intent.type != "text/plain") return ReceivedText.Unsupported
        return try {
            classifyReceived(intent.getCharSequenceExtra(key))
        } catch (_: RuntimeException) {
            ReceivedText.Unsupported
        }
    }
}
