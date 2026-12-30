package com.didiglobal.booster.android.gradle.v8_2

import com.didiglobal.booster.transform.ArtifactManager
import com.didiglobal.booster.transform.TransformContext
import com.didiglobal.booster.transform.Transformer
import io.bootstage.testkit.gradle.rules.copyFromResource
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScopedTransformCacheTest {

    @get:Rule
    val projectDir = TemporaryFolder()

    @Test
    fun `scoped transform runs again with a cached variant`() {
        projectDir.copyFromResource("src")
        projectDir.newFile("settings.gradle").writeText("rootProject.name = 'cache-test'")
        val buildFile = projectDir.newFile("build.gradle")
        buildFile.writeText("""
            plugins {
                id 'com.android.application'
                id 'com.didiglobal.booster'
            }
            repositories { google(); mavenCentral() }
            android {
                namespace 'com.didiglobal.booster.android.test'
                compileSdk 30
            }
            gradle.projectsEvaluated {
                tasks.named('transformReleaseClassesWithBooster').get()
                project.ext['booster.test.late'] = 'late value'
                project.ext['myplugin.flag'] = true
            }
        """.trimIndent())
        val provider = CacheTestTransformer::class.java
        val services = projectDir.newFolder("fixture", "META-INF", "services")
        services.resolve(Transformer::class.java.name).writeText(provider.name)
        val classpath = System.getProperty("scoped.transform.classpath").split(File.pathSeparator).map(::File) +
            File(provider.protectionDomain.codeSource.location.toURI()) + projectDir.root.resolve("fixture")
        val runner = GradleRunner.create()
            .withProjectDir(projectDir.root)
            .withPluginClasspath(classpath)
            .withArguments(
                "transformReleaseClassesWithBooster", "--configuration-cache", "--rerun-tasks",
                "-Pbooster.test.value=42", "-Pcustom.value=true"
            )
        val first = runner.build()
        assertTrue(first.output.contains("myplugin.flag=true"), first.output)
        assertTrue(first.output.contains("Configuration cache entry stored."), first.output)
        val second = runner.build()
        assertTrue(second.output.contains("Configuration cache entry reused."), second.output)
        assertEquals(TaskOutcome.SUCCESS, second.task(":transformReleaseClassesWithBooster")?.outcome)
        assertTrue(second.output.contains("Transformed cached release"), second.output)
        assertTrue(second.output.contains("com.didiglobal.booster.transform.r.inline.RInlineTransformer"), second.output)
        assertTrue(second.output.contains("myplugin.flag=true"), second.output)

        runner.withArguments(runner.arguments - "--rerun-tasks")
        assertEquals(TaskOutcome.UP_TO_DATE, runner.build().task(":transformReleaseClassesWithBooster")?.outcome)
        buildFile.writeText(buildFile.readText().replace("['myplugin.flag'] = true", "['myplugin.flag'] = false"))
        val changed = runner.build()
        assertEquals(TaskOutcome.SUCCESS, changed.task(":transformReleaseClassesWithBooster")?.outcome)
        assertTrue(changed.output.contains("myplugin.flag=false"), changed.output)
    }

}

class CacheTestTransformer : Transformer {

    override fun onPreTransform(context: TransformContext) {
        check(context.applicationId == "com.didiglobal.booster.android.test")
        check(!context.isDebuggable)
        check(context.projectDir.resolve("build.gradle").isFile)
        check(context.hasProperty("booster.test.value"))
        check(context.getProperty("booster.test.value", 0) == 42)
        check(context.getProperty("custom.value", false))
        check(context.getProperty("booster.test.late", "") == "late value")
        check(context.hasProperty("myplugin.flag"))
        println("myplugin.flag=${context.getProperty("myplugin.flag", false)}")
        check(context.artifacts.get(ArtifactManager.MERGED_MANIFESTS).single().isFile)
        check(context.artifacts.get(ArtifactManager.SYMBOL_LIST).single().isFile)
    }

    override fun transform(context: TransformContext, bytecode: ByteArray) = bytecode

    override fun onPostTransform(context: TransformContext) {
        println("Transformed cached ${context.name}")
    }

}
