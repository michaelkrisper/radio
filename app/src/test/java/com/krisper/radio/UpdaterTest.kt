package com.krisper.radio

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdaterTest {
    @Test
    fun reads_the_version_file_the_ci_writes() {
        val r = Updater.parse("""{"versionCode":1009,"versionName":"0.1.9","apk":"radio-0.1.9.apk","sha256":"ab12"}""")
        assertEquals(Updater.Release(1009, "0.1.9", "radio-0.1.9.apk", "ab12"), r)
    }

    @Test
    fun basic_auth_is_user_colon_password_in_base64() {
        assertEquals("Basic cGl4ZWw6Z2VoZWlt", Updater.basic("pixel", "geheim"))
    }

    @Test
    fun sha256_is_lowercase_hex() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Updater.sha256(ByteArray(0)))
    }
}
