# R8 full mode is on by default (AGP 8). Everything the app needs is reachable from the
# manifest, so no keep rules are required.

# Strip verbose/debug logging calls from release builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
