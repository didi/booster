### Consumer rules in scoped class archives

The scoped transform preserves files under `META-INF/proguard/` and
`META-INF/com.android.tools/` when a downstream application or R8 directly
consumes the output JAR. A matching R8 rule normally suppresses legacy rules
for an entire archive. Booster keeps each input's fallback rules active for
the versions where that input has no matching target. Colliding names get
stable suffixes.

AGP can collect rules from the original dependencies separately. In the AGP
8.10 fixture, the producing app retained the same classes with and without
Booster. The difference was observable when a second app consumed the merged
JAR. The original app's reported shrinking failure remains unconfirmed.
