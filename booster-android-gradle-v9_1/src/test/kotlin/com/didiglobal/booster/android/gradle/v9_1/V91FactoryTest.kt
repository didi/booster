package com.didiglobal.booster.android.gradle.v9_1

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class V91FactoryTest {

    @Test
    fun `factory exposes AGP 9 revision and implementation`() {
        val factory = V91Factory()

        assertEquals(9, factory.revision.major)
        assertEquals(1, factory.revision.minor)
        assertSame(V91, factory.newAGPInterface())
    }
}
