package com.didiglobal.booster.gradle

import org.gradle.testfixtures.ProjectBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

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

    @Test
    fun `scoped inputs inherit namespaced scalar extras without capturing project objects`() {
        val root = ProjectBuilder.builder().build()
        val project = ProjectBuilder.builder().withParent(root).withProjectDir(root.file("app").apply { mkdirs() }).build()
        val task = project.tasks.create("transform", BoosterTransformTask::class.java).apply {
            applicationId = "app"
        }
        root.extensions.extraProperties.set("myplugin.level", 7)
        root.extensions.extraProperties.set("myplugin.flag", false)
        project.extensions.extraProperties.set("myplugin.flag", true)
        project.extensions.extraProperties.set("myplugin.object", project)
        project.extensions.extraProperties.set("unrelated", "value")
        project.extensions.extraProperties.set("booster.option", "separate")

        val settings = task.inputs.properties["transformProperties"]
        assertEquals(mapOf("myplugin.level" to "7", "myplugin.flag" to "true"), settings)
    }

    @Test
    fun `cache restoration fails if a configured transformer disappears`() {
        val project = ProjectBuilder.builder().build()
        val task = project.tasks.create("transform", BoosterTransformTask::class.java)
        task.transformerProviders.set(listOf("com.example.MissingTransformer"))

        val error = assertFailsWith<IllegalStateException> { task.taskAction() }
        assertTrue(error.message.orEmpty().contains("com.example.MissingTransformer"))
    }

}
