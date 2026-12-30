package com.didiglobal.booster.android.gradle.v9_2

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class V92FactoryTest {

    @Test
    fun `factory exposes AGP 9 revision and implementation`() {
        val factory = V92Factory()

        assertEquals(9, factory.revision.major)
        assertEquals(2, factory.revision.minor)
        assertSame(V92, factory.newAGPInterface())
    }
}
