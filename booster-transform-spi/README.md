# booster-transform-spi

This module provides [Transformer SPI](./src/main/kotlin/com/didiglobal/booster/transform/Transformer.kt) for static analysing and bytecode manipulation.

## Examples

- [booster-transform-bugfix-toast](../booster-transform-bugfix-toast)
- [booster-transform-lint](../booster-transform-lint)
- [booster-transform-r-inline](../booster-transform-r-inline)
- [booster-transform-usage](../booster-transform-usage)

## Generate additional classes

Use a program-scoped transformer when one input generates more than one class.
Return the transformed input as usual and call `emitClass` once for each extra class.
For example, a weaver that returns a primary class and a list of helpers can use this pattern.

```kotlin
import com.didiglobal.booster.transform.emitClass

override val scope = TransformScope.PROGRAM

override fun transform(context: TransformContext, bytecode: ByteArray): ByteArray {
    val result = weaver.weave(bytecode)
    result.helpers.forEach { helper -> context.emitClass(helper) }
    return result.primary
}
```

Each helper must contain a complete class file with its own unique internal name.
Booster writes the helpers to the output JAR after the parallel visitors finish.
Finish all calls to `emitClass` before `transform` returns.
The output is closed by `onPostTransform`, so emitting a class there throws
`IllegalStateException`.
Helpers bypass subsequent visitors, so emit their final bytecode.
A duplicate name, including a collision with an input class, fails the build.

Leave `booster.transform.mode` set to `auto` or select `scoped-artifacts`.
AGP's per-class instrumentation cannot add new classes.
