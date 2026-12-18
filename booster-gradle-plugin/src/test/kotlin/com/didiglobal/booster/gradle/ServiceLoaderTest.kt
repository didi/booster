package com.didiglobal.booster.gradle

import com.didiglobal.booster.transform.TransformContext
import com.didiglobal.booster.transform.Transformer
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertEquals

class ServiceLoaderTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `inline comments preserve all transformers in the same service file`() {
        val first = FirstTransformer::class.java.name
        val second = SecondTransformer::class.java.name
        val third = ThirdTransformer::class.java.name
        val services = temporaryFolder.newFolder("META-INF", "services")
        services.resolve(Transformer::class.java.name).writeText("""
            $first
            $second # inline comment

                # indented comment
            $third#no space
        """.trimIndent())

        URLClassLoader(arrayOf(temporaryFolder.root.toURI().toURL()), javaClass.classLoader).use { loader ->
            assertEquals(listOf(first, second, third), loadTransformers(loader).map { it.javaClass.name })
        }
    }

    open class FirstTransformer : Transformer {
        override fun transform(context: TransformContext, bytecode: ByteArray) = bytecode
    }

    class SecondTransformer : FirstTransformer()
    class ThirdTransformer : FirstTransformer()
}
