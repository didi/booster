# ActivityThreadCallback calls the hidden android.app.ActivityThread, which is not part of android.jar.
# Without this rule R8 fails minified builds with "Missing class android.app.ActivityThread".
-dontwarn android.app.ActivityThread
