package com.didiglobal.booster.gradle

import org.gradle.testkit.runner.GradleRunner
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Properties

/**
 * Bootstage 2.1.0 joins paths with a literal colon and writes raw backslashes.
 * Replace its file after the JUnit rule starts, before the fixture loads TestCase providers.
 */
internal fun TemporaryFolder.writeTestKitClasspath(testClass: Class<*>) {
    val testClasses = File(testClass.protectionDomain.codeSource.location.toURI())
    val pluginClasspath = GradleRunner.create().withPluginClasspath().pluginClasspath
    root.resolve("plugin-under-test-classpath.properties").writeClasspath(listOf(testClasses) + pluginClasspath)
}

internal fun File.writeClasspath(entries: List<File>, separator: String = File.pathSeparator) {
    val properties = Properties().apply {
        setProperty("classpath", entries.joinToString(separator) { it.path })
    }
    outputStream().use { properties.store(it, null) }
}
