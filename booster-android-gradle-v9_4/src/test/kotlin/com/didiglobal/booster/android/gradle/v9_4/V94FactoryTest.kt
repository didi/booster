package com.didiglobal.booster.android.gradle.v9_4

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class V94FactoryTest {

    @Test
    fun `factory exposes AGP 9 revision and implementation`() {
        val factory = V94Factory()

        assertEquals(9, factory.revision.major)
        assertEquals(4, factory.revision.minor)
        assertSame(V94, factory.newAGPInterface())
    }
}
