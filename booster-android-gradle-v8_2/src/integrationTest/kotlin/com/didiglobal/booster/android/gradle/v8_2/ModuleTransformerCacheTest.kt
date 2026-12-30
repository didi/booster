package com.didiglobal.booster.android.gradle.v8_2

import com.didiglobal.booster.transform.TransformContext
import com.didiglobal.booster.transform.Transformer
import io.bootstage.testkit.gradle.rules.copyFromResource
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ModuleTransformerCacheTest {

    @get:Rule
    val projectDir = TemporaryFolder()

    @Test
    fun `a cache hit keeps both module transformers and module ASM delegates`() {
        projectDir.copyFromResource("src")
        val app = projectDir.newFolder("app")
        check(projectDir.root.resolve("src").renameTo(app.resolve("src")))
        projectDir.newFile("settings.gradle").writeText("rootProject.name = 'module-test'; include ':app'")
        val (delegates, plugins) = System.getProperty("scoped.transform.classpath")
            .split(File.pathSeparator).map(::File).partition { it.name.startsWith("booster-transform-r-inline-") }
        val libs = projectDir.newFolder("app", "libs")
        delegates.single().copyTo(libs.resolve("inline.jar"))
        val module = libs.resolve("module.jar")
        writeModuleJar(module, "one")
        projectDir.newFile("plugin-classpath.txt").writeText(plugins.joinToString("\n"))
        projectDir.newFile("build.gradle").writeText("""
            buildscript {
                dependencies { classpath files(file('plugin-classpath.txt').readLines()) }
            }
        """.trimIndent())
        app.resolve("build.gradle").writeText("""
            buildscript {
                dependencies { classpath files('libs/module.jar', 'libs/inline.jar') }
            }
            apply plugin: 'com.android.application'
            apply plugin: 'com.didiglobal.booster'
            repositories { google(); mavenCentral() }
            android {
                namespace 'com.didiglobal.booster.android.test'
                compileSdk 30
            }
        """.trimIndent())

        val task = ":app:transformReleaseClassesWithBooster"
        val runner = GradleRunner.create().withProjectDir(projectDir.root)
            .withArguments(task, "--configuration-cache", "--rerun-tasks", "--stacktrace")
        val first = runner.build()
        assertTrue(first.output.contains("Configuration cache entry stored."), first.output)
        val second = runner.build()
        assertTrue(second.output.contains("Configuration cache entry reused."), second.output)
        for (run in listOf(first, second)) {
            assertEquals(TaskOutcome.SUCCESS, run.task(task)?.outcome)
            assertTrue(run.output.contains("Module transformer one"), run.output)
            assertTrue(run.output.contains("com.didiglobal.booster.transform.r.inline.RInlineTransformer"), run.output)
        }

        runner.withArguments(runner.arguments - "--rerun-tasks")
        assertEquals(TaskOutcome.UP_TO_DATE, runner.build().task(task)?.outcome)
        writeModuleJar(module, "two")
        val changed = runner.build()
        assertEquals(TaskOutcome.SUCCESS, changed.task(task)?.outcome)
        assertTrue(changed.output.contains("Module transformer two"), changed.output)
    }

    @Test
    fun `explicit configuration-cache compatible instances retain constructor state`() {
        projectDir.copyFromResource("src")
        projectDir.newFile("settings.gradle").writeText("rootProject.name = 'explicit-test'")
        projectDir.newFile("build.gradle").writeText("""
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
                tasks.named('transformReleaseClassesWithBooster').get().transformers =
                    [new ${ExplicitTransformer::class.java.name}('constructor state')]
            }
        """.trimIndent())
        val classpath = System.getProperty("scoped.transform.classpath").split(File.pathSeparator).map(::File)
        val runner = GradleRunner.create().withProjectDir(projectDir.root)
            .withPluginClasspath(classpath + File(ExplicitTransformer::class.java.protectionDomain.codeSource.location.toURI()))
            .withArguments("transformReleaseClassesWithBooster", "--configuration-cache", "--rerun-tasks",
                "-Pbooster.transform.mode=scoped-artifacts")
        val first = runner.build()
        assertTrue(first.output.contains("Explicit transformer with constructor state"), first.output)
        val second = runner.build()
        assertTrue(second.output.contains("Configuration cache entry reused."), second.output)
        assertTrue(second.output.contains("Explicit transformer with constructor state"), second.output)
    }

    private fun writeModuleJar(file: File, version: String) {
        val provider = ModuleTransformer::class.java
        val path = provider.name.replace('.', '/') + ".class"
        JarOutputStream(file.outputStream()).use { jar ->
            jar.putNextEntry(JarEntry(path))
            provider.classLoader.getResourceAsStream(path)!!.use { it.copyTo(jar) }
            jar.putNextEntry(JarEntry("META-INF/services/${Transformer::class.java.name}"))
            jar.write(provider.name.toByteArray())
            jar.putNextEntry(JarEntry("module-version.txt"))
            jar.write(version.toByteArray())
        }
    }
}

class ModuleTransformer : Transformer {
    override fun transform(context: TransformContext, bytecode: ByteArray) = bytecode

    override fun onPostTransform(context: TransformContext) {
        val version = javaClass.getResourceAsStream("/module-version.txt")!!.bufferedReader().use { it.readText() }
        println("Module transformer $version")
    }
}

class ExplicitTransformer(private val label: String) : Transformer {
    override fun transform(context: TransformContext, bytecode: ByteArray) = bytecode

    override fun onPostTransform(context: TransformContext) {
        println("Explicit transformer with $label")
    }
}
