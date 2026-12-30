package com.didiglobal.booster.android.gradle.v8_2

import com.didiglobal.booster.gradle.writeClasspath
import com.didiglobal.booster.gradle.writeTestKitClasspath
import io.bootstage.testkit.gradle.TestCase
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URLClassLoader
import java.util.Properties
import java.util.ServiceLoader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class TestKitClasspathTest {

    @get:Rule
    val projectDir = TemporaryFolder()

    @Test
    fun `Windows drive letters and escaped paths survive the properties round trip`() {
        val files = listOf(File("""C:\Users\Test User\测试\classes"""), File("""D:\test\new\plugin.jar"""))
        val file = projectDir.newFile()
        file.writeClasspath(files, ";")
        assertEquals(files, file.classpath(";"))
    }

    @Test
    fun `the generated classpath contains the test provider`() {
        projectDir.writeTestKitClasspath(javaClass)
        val files = projectDir.root.resolve("plugin-under-test-classpath.properties").classpath(File.pathSeparator)
        val name = ProjectTest::class.java.name
        val services = projectDir.newFolder("fixture", "META-INF", "services")
        services.resolve(TestCase::class.java.name).writeText(name)
        val urls = (files + projectDir.root.resolve("fixture")).map { it.toURI().toURL() }.toTypedArray()

        // Keep the provider out of the parent so it has to come from the generated classpath.
        val parent = object : ClassLoader(javaClass.classLoader) {
            override fun loadClass(className: String, resolve: Boolean): Class<*> {
                if (className == name) throw ClassNotFoundException(name)
                return super.loadClass(className, resolve)
            }
        }
        URLClassLoader(urls, parent).use { loader ->
            val provider = ServiceLoader.load(TestCase::class.java, loader).single()
            assertEquals(name, provider.javaClass.name)
            assertSame(loader, provider.javaClass.classLoader)
        }
    }

    private fun File.classpath(separator: String): List<File> {
        val properties = Properties()
        inputStream().use(properties::load)
        return properties.getProperty("classpath").split(separator).map(::File)
    }
}
