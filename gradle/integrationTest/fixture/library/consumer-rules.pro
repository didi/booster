# The app's own rules do not mention this package: these classes survive R8 only if the
# library's consumer rules still reach the shrinker after Booster has rewritten the classes.
-keep class demo.library.** { *; }
