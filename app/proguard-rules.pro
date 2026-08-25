# Keep Room entities, kotlinx.serialization, and Hilt
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}

# Tink's Error Prone annotations are compile-time metadata and are not shipped
# in the Android runtime. They can be safely absent when R8 analyzes Tink.
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi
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
