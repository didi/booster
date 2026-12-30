package com.didiglobal.booster.command

import org.gradle.testfixtures.ProjectBuilder
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommandInstallerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `empty input fails without publishing a broken command`() {
        val installer = installer(tmp.newFile())
        assertFailsWith<IOException> { installer.install() }
        assertFalse(installer.location.exists())
    }

    @Test
    fun `failed replacement keeps the previous command`() {
        val input = tmp.newFile().apply { writeText("previous") }
        val installer = installer(input)
        installer.install()
        input.writeBytes(byteArrayOf())
        assertFailsWith<IOException> { installer.install() }
        assertEquals("previous", installer.location.readText())
        assertEquals(listOf("pngquant.exe"), installer.location.parentFile.list()!!.toList())
    }

    @Test
    fun `copying from the destination does not truncate the command`() {
        val installer = installer(tmp.newFile())
        val target = installer.location
        target.parentFile.mkdirs()
        target.writeText("executable")
        installer.command = Command(target.name, target.toURI().toURL())
        installer.install()
        assertEquals("executable", target.readText())
        if (File.separatorChar == '/') {
            assertTrue(target.canExecute())
        }
    }

    private fun installer(input: File): CommandInstaller {
        val project = ProjectBuilder.builder().withProjectDir(tmp.newFolder("build with spaces")).build()
        return project.tasks.create("installPngquant", CommandInstaller::class.java).apply {
            command = Command("pngquant.exe", input.toURI().toURL())
        }
    }
}
