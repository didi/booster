package com.didiglobal.booster.transform.r.inline

import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.ArtifactManager
import com.didiglobal.booster.transform.asm.AsmTransformer
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RInlineTransformerTest {

    @Test
    fun `stripped library styleable initializes without its fields`() {
        val klass = transformStyleable("library", nonTransitive = false)
        assertTrue(klass.declaredFields.isEmpty())
    }

    @Test
    fun `transitive R reads the application styleable and merged index`() {
        val klass = transformStyleable("app", nonTransitive = false)
        assertEquals(2, (klass.getField("CoordinatorLayout").get(null) as IntArray).size)
        assertEquals(0, klass.classLoader.loadClass("library.Widget").getMethod("attribute").invoke(null))
    }

    @Test
    fun `non-transitive R reads the library styleable and its local index`() {
        val klass = transformStyleable("library", nonTransitive = true)
        assertEquals(0x7f040001, klass.classLoader.loadClass("library.Widget").getMethod("attribute").invoke(null))
    }

    @Test
    fun `library styleables are kept by default on AGP 8 and later`() {
        val klass = transformStyleable("library")
        assertEquals(1, (klass.getField("CoordinatorLayout").get(null) as IntArray).size)
    }

    private fun transformStyleable(pkg: String, nonTransitive: Boolean? = null): Class<*> {
        val context = object : AbstractTransformContext("app", "debug", emptyList()) {
            @Suppress("UNCHECKED_CAST")
            override fun <T> getProperty(name: String, default: T): T =
                if (name == "android.nonTransitiveRClass" && nonTransitive != null) nonTransitive as T else default

            override val artifacts = object : ArtifactManager {
                override fun get(type: String) = when (type) {
                    ArtifactManager.SYMBOL_LIST -> listOf(PWD.resolve("src/test/resources/R.txt"))
                    else -> emptyList()
                }
            }
        }
        val name = "$pkg/R\$styleable"
        val transformer = AsmTransformer(listOf(RInlineTransformer()))
        transformer.onPreTransform(context)
        val classes = try {
            mapOf(
                name.replace('/', '.') to transformer.transform(context, styleableClass(name)),
                "library.Widget" to transformer.transform(context, widgetClass())
            )
        } finally {
            transformer.onPostTransform(context)
        }
        val loader = object : ClassLoader() {
            override fun findClass(name: String): Class<*> {
                val bytes = classes[name] ?: throw ClassNotFoundException(name)
                return defineClass(name, bytes, 0, bytes.size)
            }
        }
        return Class.forName(name.replace('/', '.'), true, loader)
    }

    private fun styleableClass(name: String): ByteArray {
        val writer = ClassWriter(ClassWriter.COMPUTE_MAXS)
        writer.visit(V1_8, ACC_PUBLIC, name, null, "java/lang/Object", null)
        writer.visitField(ACC_PUBLIC or ACC_STATIC or ACC_FINAL, "CoordinatorLayout", "[I", null, null).visitEnd()
        // The merged R.txt has index 1, while the library only declares this attribute.
        val index = if (name.startsWith("app/")) 1 else 0
        writer.visitField(ACC_PUBLIC or ACC_STATIC or ACC_FINAL, "CoordinatorLayout_statusBarBackground", "I", null, index).visitEnd()
        writer.visitMethod(ACC_STATIC, "<clinit>", "()V", null, null).apply {
            visitCode()
            visitInsn(if (index == 0) ICONST_1 else ICONST_2)
            visitIntInsn(NEWARRAY, T_INT)
            // Ordinary resource IDs must still be inlined in the retained initializer.
            visitInsn(DUP)
            visitInsn(ICONST_0)
            visitFieldInsn(GETSTATIC, "library/R\$attr", "alpha", "I")
            visitInsn(IASTORE)
            visitFieldInsn(PUTSTATIC, name, "CoordinatorLayout", "[I")
            visitInsn(RETURN)
            visitMaxs(0, 0)
            visitEnd()
        }
        writer.visitEnd()
        return writer.toByteArray()
    }

    private fun widgetClass(): ByteArray {
        val writer = ClassWriter(ClassWriter.COMPUTE_MAXS)
        writer.visit(V1_8, ACC_PUBLIC, "library/Widget", null, "java/lang/Object", null)
        writer.visitMethod(ACC_PUBLIC or ACC_STATIC, "attribute", "()I", null, null).apply {
            visitCode()
            visitFieldInsn(GETSTATIC, "library/R\$styleable", "CoordinatorLayout", "[I")
            visitFieldInsn(GETSTATIC, "library/R\$styleable", "CoordinatorLayout_statusBarBackground", "I")
            visitInsn(IALOAD)
            visitInsn(IRETURN)
            visitMaxs(0, 0)
            visitEnd()
        }
        writer.visitEnd()
        return writer.toByteArray()
    }

}
