package com.alpha.spendtracker

import com.airbnb.lottie.LottieCompositionFactory
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LottieAssetsValidationTest {
    private val names = listOf(
        "anim_app_launch.json",
        "anim_auth_hero.json",
        "anim_email_verify.json",
        "anim_verify_success.json",
        "anim_spend_saved.json",
        "anim_loading.json"
    )

    @Test
    fun allGeneratedLottieAssetsParseCleanly() {
        val rawDir = File("src/main/res/raw")
        val errors = mutableListOf<String>()
        names.forEach { name ->
            val file = File(rawDir, name)
            val json = file.readText()
            val result = LottieCompositionFactory.fromJsonStringSync(json, name)
            if (result.exception != null) {
                errors += "$name FAILED: ${result.exception?.stackTraceToString()}"
            } else {
                val comp = result.value
                assertNotNull("$name returned null composition", comp)
                println("OK: $name bounds=${comp!!.bounds} dur=${comp.duration}ms layers=${comp.layers.size} warnings=${comp.warnings}")
            }
        }
        if (errors.isNotEmpty()) {
            throw AssertionError(errors.joinToString("\n---\n"))
        }
    }
}
