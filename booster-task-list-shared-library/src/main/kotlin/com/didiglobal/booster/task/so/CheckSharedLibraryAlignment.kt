package com.didiglobal.booster.task.so

import com.android.build.api.variant.BuiltArtifactsLoader
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import java.io.File

internal abstract class CheckSharedLibraryAlignment : DefaultTask() {

    @get:InputDirectory
    abstract val apkDirectory: DirectoryProperty

    @get:Internal
    abstract val loader: Property<BuiltArtifactsLoader>

    @TaskAction
    fun checkAlignment() {
        val outputs = loader.get().load(apkDirectory.get())?.elements
        if (outputs.isNullOrEmpty()) {
            throw GradleException("No APK outputs found in ${apkDirectory.get()}")
        }
        val problems = mutableListOf<String>()
        outputs.forEach { output ->
            val apk = File(output.outputFile)
            val results = inspectSharedLibraries(apk)
            logger.lifecycle("${apk.name} — checked ${results.size} arm64-v8a/x86_64 shared libraries for 16 KB alignment")
            results.forEach { result ->
                result.problems.forEach { problems += "${apk.name}!/${result.path} — $it" }
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException(problems.joinToString("\n", "16 KB page alignment check failed\n") +
                    "\nSee https://developer.android.com/guide/practices/page-sizes")
        }
    }

}
