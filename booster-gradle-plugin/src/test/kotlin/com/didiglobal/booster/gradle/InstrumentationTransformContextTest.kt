package com.didiglobal.booster.gradle

import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.didiglobal.booster.transform.ArtifactManager
import com.didiglobal.booster.transform.TransformContext
import com.didiglobal.booster.transform.Transformer
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InstrumentationTransformContextTest {

    @get:Rule
    val dir = TemporaryFolder()

    private fun params(dependenciesInstrumented: Boolean, manifests: File, symbols: File): BoosterInstrumentationParameters {
        val project = ProjectBuilder.builder().withProjectDir(dir.newFolder()).build()
        return project.objects.newInstance(BoosterInstrumentationParameters::class.java).apply {
            projectPath.set(":app")
            variantName.set("debug")
            applicationId.set("demo.app")
            dynamicFeatureBuild.set(false)
            this.dependenciesInstrumented.set(dependenciesInstrumented)
            debuggable.set(true)
            dataBindingEnabled.set(false)
            projectDir.set(project.layout.projectDirectory)
            mergedManifests.from(manifests)
            symbolList.from(symbols)
        }
    }

    @Test
    fun `produced artifacts are found`() {
        val manifest = dir.newFolder("merged_manifest").resolve("AndroidManifest.xml").apply { writeText("<manifest/>") }
        val symbols = dir.newFile("R.txt")
        InstrumentationTransformContext(params(true, manifest.parentFile, symbols)).use { context ->
            assertEquals(listOf(manifest), context.artifacts.get(ArtifactManager.MERGED_MANIFESTS).toList())
            assertEquals(listOf(symbols), context.artifacts.get(ArtifactManager.SYMBOL_LIST).toList())
            assertTrue(context.artifacts.get(ArtifactManager.MERGED_RES).isEmpty())
        }
    }

    @Test
    fun `an artifact read before it is produced fails with the way out`() {
        val manifests = dir.root.resolve("merged_manifest")
        val symbols = dir.root.resolve("R.txt")
        InstrumentationTransformContext(params(true, manifests, symbols)).use { context ->
            for (type in listOf(ArtifactManager.MERGED_MANIFESTS, ArtifactManager.SYMBOL_LIST)) {
                val e = assertFailsWith<ArtifactNotProducedException> {
                    context.artifacts.get(type)
                }
                assertTrue(e.message!!.startsWith("Artifact $type of variant `debug` of :app is not produced yet"), e.message)
                assertTrue(e.message!!.contains("booster.transform.mode=scoped-artifacts"), e.message)
            }
        }
    }

    @Test
    fun `a transformer which reads no artifact is not affected`() {
        val context = InstrumentationTransformContext(params(true, dir.root.resolve("merged_manifest"), dir.root.resolve("R.txt")))
        context.close()
    }

    @Test
    fun `a variant which only instruments its own classes keeps the missing files`() {
        // its artifacts are inputs of the instrumentation task, a missing one is not produced at all
        val symbols = dir.root.resolve("R.txt")
        InstrumentationTransformContext(params(false, dir.root.resolve("merged_manifest"), symbols)).use { context ->
            assertEquals(listOf(symbols), context.artifacts.get(ArtifactManager.SYMBOL_LIST).toList())
        }
    }

    @Test
    fun `the failure is not swallowed by the transform unit`() {
        val reader = object : Transformer {
            override fun onPreTransform(context: TransformContext) {
                context.artifacts.get(ArtifactManager.MERGED_MANIFESTS)
            }

            override fun transform(context: TransformContext, bytecode: ByteArray) = bytecode
        }
        val unit = TransformUnit(listOf(reader))
        val params = params(true, dir.root.resolve("merged_manifest"), dir.root.resolve("R.txt"))
        repeat(2) {
            assertFailsWith<ArtifactNotProducedException> {
                unit.transform(params, FakeClassContext, ByteArray(0))
            }
        }
        unit.close()
    }

}

private object FakeClassContext : ClassContext {

    override val currentClassData: ClassData
        get() = throw UnsupportedOperationException()

    override fun loadClassData(className: String): ClassData? = null

}
