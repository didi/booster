package com.didiglobal.booster.transform

/**
 * Additional class output provided by a whole-program transform.
 */
interface ClassEmitter {

    /**
     * Emit a complete class file. Its internal name determines the output path.
     */
    fun emitClass(bytecode: ByteArray)

}

/**
 * Adds a generated class to the output of a [TransformScope.PROGRAM] transform.
 * Call from [Transformer.transform] before returning the primary class. The generated
 * bytes are final and are not passed back through the transformer chain.
 *
 * @throws IllegalStateException if class output is unavailable or has closed.
 * The output is closed before [TransformListener.onPostTransform].
 */
fun TransformContext.emitClass(bytecode: ByteArray) {
    check(this is ClassEmitter) {
        "Generating classes requires TransformScope.PROGRAM and scoped-artifacts mode"
    }
    emitClass(bytecode)
}
