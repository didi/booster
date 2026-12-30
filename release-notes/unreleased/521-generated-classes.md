### Generated classes in whole-program transforms

Program-scoped transformers can now [emit additional classes](../../booster-transform-spi/README.md#generate-additional-classes)
using `TransformContext.emitClass`. Emit complete bytecode during `transform`.
Duplicate class names fail the build, and calling `emitClass` after the JAR
is written, including from `onPostTransform`, throws `IllegalStateException`.

See [#480](https://github.com/didi/booster/issues/480).
