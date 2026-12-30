# Keep the fixture and the Booster runtime so the tests can find them by name after R8.
# demo.library is deliberately absent, see library/consumer-rules.pro.
-keep class demo.app.** { *; }
-keep class demo.core.** { *; }
-keep class demo.feature.** { *; }
-keep class com.didiglobal.booster.instrument.** { *; }
