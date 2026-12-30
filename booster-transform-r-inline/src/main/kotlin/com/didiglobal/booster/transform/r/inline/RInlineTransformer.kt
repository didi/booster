package com.didiglobal.booster.transform.r.inline

import com.didiglobal.booster.kotlinx.Wildcard
import com.didiglobal.booster.kotlinx.asIterable
import com.didiglobal.booster.kotlinx.execute
import com.didiglobal.booster.kotlinx.ifNotEmpty
import com.didiglobal.booster.kotlinx.touch
import com.didiglobal.booster.transform.AbstractTransformContext
import com.didiglobal.booster.transform.ArtifactManager.Companion.MERGED_RES
import com.didiglobal.booster.transform.ArtifactManager.Companion.SYMBOL_LIST
import com.didiglobal.booster.transform.TransformContext
import com.didiglobal.booster.transform.TransformScope
import com.didiglobal.booster.transform.asm.ClassTransformer
import com.didiglobal.booster.transform.r.inline.Build.*
import com.google.auto.service.AutoService
import org.gradle.api.logging.Logging
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.ClassWriter.COMPUTE_MAXS
import org.objectweb.asm.Opcodes.GETSTATIC
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.LdcInsnNode
import java.io.PrintWriter
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

internal const val R_STYLEABLE = "R\$styleable"
internal const val ANDROID_R = "android/R$"
internal const val COM_ANDROID_INTERNAL_R = "com/android/internal/R$"
internal const val R_REGEX = ".*/R\\\$.*|.*/R\\.*"

/**
 * Represents a class node transformer for constants shrinking
 *
 * @author johnsonlee
 */
@AutoService(ClassTransformer::class)
class RInlineTransformer : ClassTransformer {

    private var localOnly = false
    private lateinit var appPackage: String
    private lateinit var appRStyleable: String
    private var nonTransitiveR = true
    private lateinit var symbols: SymbolList
    private lateinit var ignores: Set<Wildcard>
    private lateinit var logger: PrintWriter
    private val removedR by lazy {
        ConcurrentHashMap<String, Int>()
    }

    override val name: String = ARTIFACT

    override val scope: TransformScope = TransformScope.CLASS

    override fun onPreTransform(context: TransformContext) {
        this.localOnly = context is AbstractTransformContext && context.isDynamicFeatureBuild
        this.appPackage = context.originalApplicationId.replace('.', '/')
        this.logger = getReport(context, "report.txt").touch().printWriter()
        this.symbols = SymbolList.from(context.artifacts.get(SYMBOL_LIST).single())
        this.appRStyleable = "$appPackage/$R_STYLEABLE"
        this.nonTransitiveR = context.getProperty("android.nonTransitiveRClass", true)
        this.ignores = context.getProperty(PROPERTY_IGNORES, "").trim().split(',')
                .filter(String::isNotEmpty)
                .map(Wildcard.Companion::valueOf).toSet()

        if (this.symbols.isEmpty()) {
            logger_.error("Inline R symbols failed: R.txt doesn't exist or blank")
            this.logger.println("Inlining R symbols failed: R.txt doesn't exist or blank")
            return
        }

        val retainedSymbols: Set<String>
        val deps = context.dependencies
        if (deps.any { it.contains(SUPPORT_CONSTRAINT_LAYOUT) || it.contains(JETPACK_CONSTRAINT_LAYOUT) }) {
            // Find symbols that should be retained
            retainedSymbols = context.findRetainedSymbols()
            if (retainedSymbols.isNotEmpty()) {
                this.ignores += setOf(Wildcard.valueOf("android/support/constraint/R\$id"))
                this.ignores += setOf(Wildcard.valueOf("androidx/constraintlayout/R\$id"))
                this.ignores += setOf(Wildcard.valueOf("androidx/constraintlayout/widget/R\$id"))
            }
        } else {
            retainedSymbols = emptySet()
        }

        logger.println(deps.joinToString("\n  - ", "dependencies:\n  - ", "\n"))
        logger.println("$PROPERTY_IGNORES=$ignores\n")

        retainedSymbols.ifNotEmpty { symbols ->
            logger.println("Retained symbols:")
            symbols.forEach {
                logger.println("  - R.id.$it")
            }
            logger.println()
        }

    }

    override fun transform(context: TransformContext, klass: ClassNode): ClassNode {
        // Other splits can reference these fields without seeing this module's symbol table.
        if (this.symbols.isEmpty() || (localOnly && Pattern.matches(R_REGEX, klass.name))) {
            return klass
        }
        if (this.ignores.any { it.matches(klass.name) }) {
            logger.println("Ignore `${klass.name}`")
        } else if (Pattern.matches(R_REGEX, klass.name) && klass.name != appRStyleable && !isNonTransitiveStyleable(klass.name)) {
            if (klass.fields.isNotEmpty()) {
                klass.fields.clear()
                // The generated static initializer would still write to the removed R fields.
                klass.methods.removeAll { it.name == "<clinit>" }
            }
            removedR[klass.name] = klass.bytes()
        } else {
            klass.replaceSymbolReferenceWithConstant()
        }

        return klass
    }

    private fun ClassNode.bytes() = ClassWriter(COMPUTE_MAXS).also {
        accept(it)
    }.toByteArray().size

    override fun onPostTransform(context: TransformContext) {
        val totalSize = removedR.map { it.value }.sum()
        val maxWidth = removedR.map { it.key.length }.maxOrNull()?.plus(10) ?: 10
        this.logger.run {
            println("Delete files:")
            removedR.toSortedMap().forEach {
                println(" - `${it.key}`")
            }
            println("-".repeat(maxWidth))
            println("Total: $totalSize bytes")
            println()
            close()
        }
    }

    // A library styleable array and its attribute indices belong to the same namespace.
    // The merged R.txt does not guarantee that the application R class declares them.
    private fun isNonTransitiveStyleable(owner: String) = nonTransitiveR && owner.endsWith("/$R_STYLEABLE")

    private fun ClassNode.replaceSymbolReferenceWithConstant() {
        methods.forEach { method ->
            val insns = method.instructions.iterator().asIterable().filter {
                it.opcode == GETSTATIC
            }.map {
                it as FieldInsnNode
            }.filter {
                !localOnly || (it.owner.startsWith("$appPackage/R$") && !it.owner.endsWith("/$R_STYLEABLE"))
            }.filter {
                ("I" == it.desc || "[I" == it.desc)
                        && it.owner.substring(it.owner.lastIndexOf('/') + 1).startsWith("R$")
                        && !isNonTransitiveStyleable(it.owner)
                        && !(it.owner.startsWith(COM_ANDROID_INTERNAL_R) || it.owner.startsWith(ANDROID_R))
            }

            val intFields = insns.filter { "I" == it.desc }
            val intArrayFields = insns.filter { "[I" == it.desc }

            // Replace int field with constant
            intFields.forEach { field ->
                val type = field.owner.substring(field.owner.lastIndexOf("/R$") + 3)
                try {
                    method.instructions.insertBefore(field, LdcInsnNode(symbols.getInt(type, field.name)))
                    method.instructions.remove(field)
                    logger.println(" * ${field.owner}.${field.name} => ${symbols.getInt(type, field.name)}: $name.${method.name}${method.desc}")
                } catch (e: NullPointerException) {
                    logger.println(" ! Unresolvable symbol `${field.owner}.${field.name}`: $name.${method.name}${method.desc}")
                }
            }

            // Replace library's R fields with application's R fields
            intArrayFields.forEach { field ->
                field.owner = "$appPackage/${field.owner.substring(field.owner.lastIndexOf('/') + 1)}"
            }
        }
    }

}

/**
 * Find symbols that should be retained, such as:
 *
 * - attribute `constraint_referenced_ids` in `ConstraintLayout`
 */
private fun TransformContext.findRetainedSymbols(): Set<String> {
    return artifacts.get(MERGED_RES).map {
        RetainedSymbolCollector(it).execute()
    }.flatten().toSet()
}

private val PROPERTY_PREFIX = ARTIFACT.replace('-', '.')

private val PROPERTY_IGNORES = "$PROPERTY_PREFIX.ignores"

private const val SUPPORT_CONSTRAINT_LAYOUT = "com.android.support.constraint:constraint-layout:"
private const val JETPACK_CONSTRAINT_LAYOUT = "androidx.constraintlayout:constraintlayout:"

private val logger_ = Logging.getLogger(RInlineTransformer::class.java)
