package com.didiglobal.booster.android.gradle.v9_3

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class V93FactoryTest {

    @Test
    fun `factory exposes AGP 9 revision and implementation`() {
        val factory = V93Factory()

        assertEquals(9, factory.revision.major)
        assertEquals(3, factory.revision.minor)
        assertSame(V93, factory.newAGPInterface())
    }
}
