package com.didiglobal.booster.task.artifact

import com.android.build.api.variant.BuiltArtifactsLoader
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.io.File

internal abstract class AnalyzeResources : DefaultTask() {

    @get:InputDirectory
    abstract val apkDirectory: DirectoryProperty

    @get:Internal
    abstract val loader: Property<BuiltArtifactsLoader>

    @get:OutputDirectory
    abstract val reportDirectory: DirectoryProperty

    @TaskAction
    fun analyze() {
        val outputs = loader.get().load(apkDirectory.get())?.elements
        if (outputs.isNullOrEmpty()) {
            throw GradleException("No APK outputs found in ${apkDirectory.get()}")
        }

        val canSuggestAliases = outputs.singleOrNull()?.filters?.isEmpty() == true
        val reports = reportDirectory.get().asFile
        val apks = outputs.map { File(it.outputFile) }.sortedBy { it.name }
        val report = reports.resolve("report.txt")
        report.bufferedWriter().use { writer ->
            apks.forEach { apk ->
                val audit = auditResources(apk)
                writer.appendLine(apk.name)
                writer.appendLine(audit.report())
                if (canSuggestAliases) {
                    reports.resolve("drawable-aliases.xml").writeText(audit.aliasesXml())
                }
            }
            if (!canSuggestAliases) {
                reports.resolve("drawable-aliases.xml").writeText("<resources/>\n")
                writer.appendLine("Skipping drawable aliases because configurations may be split across APKs.")
            }
        }
        logger.lifecycle("APK resource report written to $report")
    }

}
