# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in <Android SDK>/tools/proguard/proguard-android.txt
# You can edit the include path and order by changing the proguardFiles
# directive in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Add any project specific keep options here:

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}
-keep class com.criticalblue.approovsdk.** {*;}

# Outcome.java finds the Approov service layer exceptions and reads the ARC by name
-keepnames class io.approov.service.grpc.Approov*Exception
-keepclassmembers class io.approov.service.grpc.ApproovRejectionException {
    public java.lang.String getARC();
    public java.lang.String getRejectionReasons();
}

# The Approov SDK refers to androidx.annotation, which this app does not include. Annotations are not needed
# at runtime.
-dontwarn androidx.annotation.**
