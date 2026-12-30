package com.didiglobal.booster.android.gradle.v8_2

import io.bootstage.testkit.gradle.rules.copyFromResource
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MergeResourcesProviderTest {

    @get:Rule
    val dir = TemporaryFolder()

    @Test
    fun `wire merge resources during application variant registration`() = checkVariant("application")

    @Test
    fun `wire merge resources during library variant registration`() = checkVariant("library")

    private fun checkVariant(type: String) {
        dir.copyFromResource("src")
        dir.newFile("settings.gradle").writeText("rootProject.name = 'early-resources'")
        dir.newFile("build.gradle").writeText("""
            plugins { id 'com.android.$type' }
            android {
                namespace 'com.didiglobal.booster.android.test'
                compileSdk 30
            }
            androidComponents.onVariants(androidComponents.selector().all()) { variant ->
                def merge = com.didiglobal.booster.gradle.VariantKt.getMergeResourcesTaskProvider(variant)
                if (variant.name == 'debug') {
                    assert merge.name == 'mergeDebugResources'
                    merge.configure { task ->
                        task.doLast { logger.lifecycle("Configured debug merge task") }
                    }
                    tasks.register('checkResources') { dependsOn(merge) }
                }
            }
        """.trimIndent())
        val runner = GradleRunner.create()
            .withProjectDir(dir.root)
            .withPluginClasspath(System.getProperty("merge.resources.classpath").split(File.pathSeparator).map(::File))
            .withArguments("checkResources", "--configuration-cache", "--rerun-tasks")
        val first = runner.build()
        assertEquals(TaskOutcome.SUCCESS, first.task(":mergeDebugResources")?.outcome)
        assertNull(first.task(":mergeReleaseResources"))
        assertTrue(first.output.contains("Configured debug merge task"), first.output)
        val second = runner.build()
        assertTrue(second.output.contains("Configuration cache entry reused."), second.output)
        assertEquals(TaskOutcome.SUCCESS, second.task(":mergeDebugResources")?.outcome)
        assertTrue(second.output.contains("Configured debug merge task"), second.output)
    }
}
