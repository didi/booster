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
        val task = project.tasks.create("transform", BoosterTransformTask::class.java).apply {
            applicationId = "app"
        }

        assertEquals(emptyMap<String, String>(), task.inputs.properties["boosterProperties"])
        project.extensions.extraProperties.set(ignores, "android/*,androidx/*")
        assertEquals(mapOf(ignores to "android/*,androidx/*"), task.inputs.properties["boosterProperties"])
    }

}
