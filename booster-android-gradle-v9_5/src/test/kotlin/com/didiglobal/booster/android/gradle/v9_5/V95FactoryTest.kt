package com.didiglobal.booster.android.gradle.v9_5

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class V95FactoryTest {

    @Test
    fun `factory exposes AGP 9 revision and implementation`() {
        val factory = V95Factory()

        assertEquals(9, factory.revision.major)
        assertEquals(5, factory.revision.minor)
        assertSame(V95, factory.newAGPInterface())
    }
}
