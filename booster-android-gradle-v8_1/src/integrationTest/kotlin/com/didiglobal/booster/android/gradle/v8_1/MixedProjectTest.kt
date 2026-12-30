package com.didiglobal.booster.android.gradle.v8_1

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class MixedProjectTest {

    @get:Rule
    val projectDir = TemporaryFolder()

    @Test
    fun `a Java dependency does not need an Android extension during variant traversal`() {
        projectDir.newFile("settings.gradle").writeText("""
            rootProject.name = 'mixed'
            include ':lib'
        """.trimIndent())
        projectDir.newFolder("lib").resolve("build.gradle").writeText("plugins { id 'java-library' }")
        projectDir.newFolder("lib", "src", "main", "java").resolve("Example.java").writeText(
                "package com.example.lib; public class Example {}"
        )
        projectDir.newFile("build.gradle").writeText("""
            import com.didiglobal.booster.gradle.ProjectKt
            import kotlin.jvm.functions.Function1

            plugins { id 'com.android.application' }
            android {
                namespace 'com.example.mixed'
                compileSdk 30
            }
            dependencies { implementation project(':lib') }

            tasks.register('checkUpstream') {
                dependsOn ':lib:jar'
                doLast {
                    def debug = { variants -> variants.findAll { it.name == 'debug' } } as Function1
                    def upstream = ProjectKt.getUpstreamProjects(project, true, debug)
                    assert upstream*.path == [':lib']
                    def lib = upstream.first()
                    assert ProjectKt.getVariants(lib).empty
                    def jars = ProjectKt.getJarTaskProviders(lib, debug)
                    assert jars*.name == ['jar']
                    def outputs = ProjectKt.getJars(lib, debug)
                    assert outputs.size() == 1
                    assert outputs.first().isFile()
                }
            }
        """.trimIndent())

        val result = GradleRunner.create()
                .withProjectDir(projectDir.root)
                .withPluginClasspath(System.getProperty("mixed.project.classpath").split(File.pathSeparator).map(::File))
                .withArguments("checkUpstream", "--stacktrace")
                .build()
        assertEquals(TaskOutcome.SUCCESS, result.task(":checkUpstream")?.outcome)
    }
}
