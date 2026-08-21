package com.ypk.financetracker

import java.io.File
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

/**
 * Guardrail (T-105): the app must not declare INTERNET permission.
 * Reads the source AndroidManifest so the check works without relying on a merged APK.
 */
class ManifestPermissionTest {

    @Test
    fun `manifest must not declare INTERNET permission`() {
        val manifest = resolveManifest()
        val text = manifest.readText()
        assertFalse(
            text.contains("android.permission.INTERNET"),
            "INTERNET permission must not be present in ${manifest.absolutePath}",
        )
    }

    private fun resolveManifest(): File {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
            File("../app/src/main/AndroidManifest.xml"),
        )
        candidates.firstOrNull { it.isFile }?.let { return it }

        val resource = javaClass.classLoader?.getResource("AndroidManifest.xml")
            ?: javaClass.classLoader?.getResource("META-INF/AndroidManifest.xml")
        if (resource != null) {
            val asFile = File(resource.toURI())
            if (asFile.isFile) return asFile
        }

        error(
            "Could not locate AndroidManifest.xml. Tried: " +
                candidates.joinToString { it.absolutePath },
        )
    }
}
