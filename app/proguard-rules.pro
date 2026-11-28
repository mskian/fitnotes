-repackageclasses 'o'
-allowaccessmodification
-overloadaggressively
-mergeinterfacesaggressively
-optimizationpasses 5

-renamesourcefileattribute ""
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNull(...);
    public static void checkNotNullParameter(...);
    public static void checkNotNullExpressionValue(...);
    public static void checkExpressionValueIsNotNull(...);
    public static void checkReturnedValueIsNotNull(...);
    public static void checkFieldIsNotNull(...);
}

-assumenosideeffects class kotlinx.coroutines.DebugKt {
    boolean getASSERTIONS_ENABLED() return false;
    boolean getDEBUG() return false;
    boolean getRECOVER_STACK_TRACES() return false;
}

-assumenosideeffects class kotlinx.coroutines.internal.FastServiceLoader {
    boolean getANDROID_DETECTED() return true;
}

-keep class com.santhoshveer.fitnotes.notifications.NoteReminderReceiver { *; }
-keep class com.santhoshveer.fitnotes.notifications.FitbitAlertService { *; }
-keep class com.santhoshveer.fitnotes.notifications.FitbitAlertJobService { *; }

# Keep Fitbit Golden Gate native JNI classes, methods, and callbacks intact under R8 full mode
-keep class com.fitbit.goldengate.bindings.** { *; }
-keepclassmembers class * {
    native <methods>;
}
-keep class com.santhoshveer.fitnotes.ble.airbuzz.** { *; }

-dontwarn okio.**
-dontwarn okhttp3.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn timber.log.**
-dontwarn io.reactivex.**

-keepattributes *Annotation*

-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}
