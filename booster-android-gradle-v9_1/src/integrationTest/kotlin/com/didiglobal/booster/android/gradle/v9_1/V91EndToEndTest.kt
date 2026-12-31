package com.didiglobal.booster.android.gradle.v9_1

import com.didiglobal.booster.gradle.BoosterEndToEndTest
import org.junit.Ignore
import org.junit.Test

private const val KNOWN_ISSUE = "AGP 9 adds kotlin-stdlib to every module, so the dependencies of each library module are instrumented " +
        "before the merged manifest and R.txt exist. Booster doesn't instrument such an app unless it's forced to, " +
        "see `forced instrumentation works or explains which artifact is missing`"

class V91EndToEndTest : BoosterEndToEndTest(agpVersion = "9.1.0", gradleVersion = "9.3.1") {

    @Test
    @Ignore(KNOWN_ISSUE)
    override fun `instrumentation transforms a minified multi-module app`() = Unit

    @Test
    @Ignore(KNOWN_ISSUE)
    override fun `instrumentation keeps dynamic feature classes in their split`() = Unit

}
