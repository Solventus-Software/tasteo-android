# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Keep JavaScript interface methods
-keepclassmembers class com.tasteo.pos.PrinterBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep data classes used for JSON serialization
-keep class com.tasteo.pos.OrderData { *; }
-keep class com.tasteo.pos.OrderItem { *; }
-keep class com.tasteo.pos.ItemOption { *; }

# Keep USB printer exception classes (used by Result<Unit> error handling)
-keep class com.tasteo.pos.PrinterNotConnectedException { *; }
-keep class com.tasteo.pos.EndpointNotFoundException { *; }
-keep class com.tasteo.pos.InterfaceClaimException { *; }
-keep class com.tasteo.pos.BulkTransferException { *; }

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
