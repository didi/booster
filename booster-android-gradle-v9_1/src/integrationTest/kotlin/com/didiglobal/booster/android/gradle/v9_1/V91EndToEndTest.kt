package com.didiglobal.booster.android.gradle.v9_1

import com.didiglobal.booster.gradle.BoosterEndToEndTest
import org.junit.Ignore
import org.junit.Test

private const val KNOWN_ISSUE = "AGP 9 adds kotlin-stdlib to every module, so each library module has an external dependency: " +
        "see `instrumentation builds a library module with external dependencies`"

class V91EndToEndTest : BoosterEndToEndTest(agpVersion = "9.1.0", gradleVersion = "9.3.1") {

    @Test
    @Ignore(KNOWN_ISSUE)
    override fun `instrumentation transforms a minified multi-module app`() = Unit

    @Test
    @Ignore(KNOWN_ISSUE)
    override fun `instrumentation keeps dynamic feature classes in their split`() = Unit

}
