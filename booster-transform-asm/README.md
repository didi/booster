# booster-transform-asm

This module is an [ASM](https://asm.ow2.io/)-based implementation of [booster-transform-spi](./booster-transform-spi)

## Diagnose operand stack errors

To verify the classes emitted by the ASM transformer before dexing, add this setting to `gradle.properties` and rebuild the affected variant.

```properties
booster.transform.verify=true
```

Verification is off by default. It runs ASM's `BasicVerifier` on the emitted methods and stops the build on a data-flow error. The error includes the class, method descriptor and ASM diagnostic, including an instruction index when available. This check does not load application classes, resolve their full type hierarchy or run the Android dexer.
