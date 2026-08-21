# Keep Room entities, kotlinx.serialization, and Hilt
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class com.ypk.financetracker.**$$serializer { *; }
-keepclassmembers class com.ypk.financetracker.** {
    *** Companion;
}
-keepclasseswithmembers class com.ypk.financetracker.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Strip android.util.Log in release
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
    public static *** w(...);
    public static *** e(...);
}
