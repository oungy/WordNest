package io.github.oungy.wordnest.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class ServiceConfig(val model: String = "", val choices: List<String> = emptyList()) {
    val ready get() = model.isNotBlank() && model in choices
}

/** Use on IO only. No API secret is ever returned to the UI. */
// The KTX edit extension does not expose commit() failure. Never report an unsaved key as verified.
@android.annotation.SuppressLint("UseKtx")
internal class ApiKeyStore(context: Context, private val alias: String = "wordnest.deepseek.v1") {
    private val prefs = context.getSharedPreferences(alias, Context.MODE_PRIVATE)
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun config(): ServiceConfig {
        if (!prefs.contains("payload")) return ServiceConfig()
        val choices = prefs.getString("models", "").orEmpty().split('\n').filter { it.isNotBlank() }
        return ServiceConfig(prefs.getString("model", "").orEmpty(), choices)
    }

    fun choose(model: String) {
        require(model in config().choices)
        check(prefs.edit().putString("model", model).commit())
    }

    fun replace(secret: String, choices: List<String>): ServiceConfig {
        require(secret.isNotBlank() && choices.isNotEmpty())
        val key = store().getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore",
        ).apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        val payload = cipher.iv + cipher.doFinal(secret.toByteArray())
        check(cipher.iv.size == 12)
        val selected = config().model.takeIf { it in choices }
            ?: choices.firstOrNull { it.contains("flash", ignoreCase = true) } ?: choices.first()
        check(prefs.edit().putString("payload", Base64.encodeToString(payload, Base64.NO_WRAP))
            .putString("models", choices.joinToString("\n")).putString("model", selected).commit())
        return config()
    }

    fun secret(): String {
        val bytes = Base64.decode(checkNotNull(prefs.getString("payload", null)), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, store().getKey(alias, null), GCMParameterSpec(128, bytes, 0, 12))
        return cipher.doFinal(bytes, 12, bytes.size - 12).toString(Charsets.UTF_8)
    }

    fun clear() {
        check(prefs.edit().clear().commit())
        store().deleteEntry(alias)
    }
}
