package com.didiglobal.booster.gradle

import org.gradle.testfixtures.ProjectBuilder
import kotlin.test.Test
import kotlin.test.assertEquals

class BoosterTransformTaskTest {

    @Test
    fun `changing R inline ignores changes the scoped transform inputs`() {
        val project = ProjectBuilder.builder().build()
        val ignores = "booster.transform.r.inline.ignores"
        project.extensions.extraProperties.set("unrelated", "value")
        fun inputs(name: String) = project.tasks.create(name, BoosterTransformTask::class.java).apply {
            applicationId = "app"
        }.inputs.properties

        assertEquals(emptyMap<String, String>(), inputs("before")["boosterProperties"])
        project.extensions.extraProperties.set(ignores, "android/*,androidx/*")
        assertEquals(mapOf(ignores to "android/*,androidx/*"), inputs("after")["boosterProperties"])
    }

}
