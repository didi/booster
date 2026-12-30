package com.didiglobal.booster.command

import com.didiglobal.booster.kotlinx.OS
import com.didiglobal.booster.kotlinx.file
import org.gradle.api.DefaultTask
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * Represents a task for command installation
 *
 * @author johnsonlee
 */
@CacheableTask
open class CommandInstaller : DefaultTask() {

    @get:Input
    lateinit var command: Command

    @get:OutputFile
    val location: File
        get() = project.buildDir.file("bin", command.name)

    @TaskAction
    fun install() {
        logger.info("Installing $command => $location")

        val target = location.toPath()
        val directory = Files.createDirectories(target.parent)
        val staged = Files.createTempFile(directory, "booster-", ".tmp")
        try {
            val size = command.location.openStream().use { input ->
                Files.copy(input, staged, REPLACE_EXISTING)
            }
            if (size == 0L) {
                throw IOException("Cannot install empty command $command")
            }
            // Windows executables inherit permissions from the destination directory.
            if (!OS.isWindows() && !staged.toFile().setExecutable(true, true)) {
                throw IOException("Cannot make $location executable")
            }
            Files.move(staged, target, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(staged)
        }
    }

}
