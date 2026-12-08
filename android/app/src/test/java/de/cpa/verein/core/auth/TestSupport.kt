package de.cpa.verein.core.auth

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import java.io.File
import java.util.Base64

/** Reversible stand-in for the Keystore cipher (the Keystore isn't available in JVM tests). */
class FakeCipher : TokenCipher {
    override fun encrypt(plain: String): String =
        "enc:" + Base64.getEncoder().encodeToString(plain.reversed().toByteArray())

    override fun decrypt(encrypted: String): String? =
        encrypted.removePrefix("enc:").takeIf { encrypted.startsWith("enc:") }?.let {
            String(Base64.getDecoder().decode(it)).reversed()
        }
}

fun testTokenStore(
    dir: File,
    scope: CoroutineScope,
): TokenStore =
    TokenStore(
        PreferenceDataStoreFactory.create(scope = scope) { File(dir, "auth.preferences_pb") },
        FakeCipher(),
    )
