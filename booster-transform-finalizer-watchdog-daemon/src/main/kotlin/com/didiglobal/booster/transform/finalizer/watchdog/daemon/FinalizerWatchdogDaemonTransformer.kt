package com.didiglobal.booster.transform.finalizer.watchdog.daemon

import com.didiglobal.booster.kotlinx.touch
import com.didiglobal.booster.transform.ArtifactManager
import com.didiglobal.booster.transform.TransformContext
import com.didiglobal.booster.transform.TransformScope
import com.didiglobal.booster.transform.asm.ClassTransformer
import com.didiglobal.booster.transform.asm.className
import com.didiglobal.booster.transform.asm.defaultOnCreate
import com.didiglobal.booster.transform.asm.findAll
import com.didiglobal.booster.transform.finalizer.watchdog.daemon.Build.ARTIFACT
import com.didiglobal.booster.transform.util.ComponentHandler
import com.google.auto.service.AutoService
import org.objectweb.asm.ClassReader
import org.objectweb.asm.Opcodes.ACC_ABSTRACT
import org.objectweb.asm.Opcodes.ACC_FINAL
import org.objectweb.asm.Opcodes.ACC_PUBLIC
import org.objectweb.asm.Opcodes.ACC_STATIC
import org.objectweb.asm.Opcodes.ATHROW
import org.objectweb.asm.Opcodes.INVOKESTATIC
import org.objectweb.asm.Opcodes.RETURN
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.MethodInsnNode
import java.io.PrintWriter
import javax.xml.parsers.SAXParserFactory

/**
 * Installs the watchdog hook at application startup. See TROUBLESHOOTING.md for skipped hooks.
 *
 * @author neighbWang
 */
@AutoService(ClassTransformer::class)
class FinalizerWatchdogDaemonTransformer : ClassTransformer {

    private lateinit var logger: PrintWriter
    private val applications = mutableSetOf<String>()

    override val name: String = ARTIFACT

    override val scope: TransformScope = TransformScope.CLASS

    override fun onPreTransform(context: TransformContext) {
        val parser = SAXParserFactory.newInstance().newSAXParser()
        context.artifacts.get(ArtifactManager.MERGED_MANIFESTS).forEach { manifest ->
            val handler = ComponentHandler()
            parser.parse(manifest, handler)
            applications.addAll(handler.applications)
        }

        this.logger = getReport(context, "report.txt").touch().printWriter()
    }

    override fun onPostTransform(context: TransformContext) {
        this.logger.close()
    }

    override fun transform(context: TransformContext, klass: ClassNode): ClassNode {
        if (!this.applications.contains(klass.className)) {
            return klass
        }

        val method = klass.methods.find { it.name == "onCreate" && it.desc == "()V" } ?: run {
            val problem = context.onCreateOverrideProblem(klass.superName)
            if (problem != null) {
                logger.println(" ! Skip ${klass.name}.onCreate()V ($problem)")
                return klass
            }
            klass.defaultOnCreate.also { klass.methods.add(it) }
        }

        method.instructions.findAll(RETURN, ATHROW).forEach {
            method.instructions.insertBefore(it, MethodInsnNode(INVOKESTATIC, FINALIZER_WATCHDOG_DAEMON_KILLER, "kill", "()V", false))
            logger.println(" + $FINALIZER_WATCHDOG_DAEMON_KILLER.kill()V: ${klass.name}.${method.name}${method.desc} ")
        }

        return klass
    }
}

// Instrumentation exposes the hierarchy but may not expose application bytecode.
// Only synthesize an override if the nearest inherited method is known to be safe.
private fun TransformContext.onCreateOverrideProblem(superName: String): String? {
    var owner: String? = superName
    val visited = mutableSetOf<String>()
    while (owner != null && visited.add(owner)) {
        if (owner == "android/app/Application") return null

        val parent = ClassNode()
        try {
            val stream = klassPool.classLoader.getResourceAsStream("$owner.class")
                ?: return "cannot inspect $owner"
            stream.use {
                ClassReader(it).accept(parent, ClassReader.SKIP_CODE or ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES)
            }
        } catch (e: Exception) {
            return "cannot inspect $owner (${e.message})"
        }

        val method = parent.methods.find { it.name == "onCreate" && it.desc == "()V" }
        if (method != null) {
            return when {
                method.access and ACC_FINAL != 0 -> "$owner.onCreate()V is final"
                method.access and (ACC_PUBLIC or ACC_ABSTRACT or ACC_STATIC) != ACC_PUBLIC ->
                    "$owner.onCreate()V is not a public concrete instance method"
                else -> null
            }
        }
        owner = parent.superName
    }
    return "no inherited onCreate()V could be resolved"
}

private const val FINALIZER_WATCHDOG_DAEMON_KILLER = "com/didiglobal/booster/instrument/FinalizerWatchdogDaemonKiller"
