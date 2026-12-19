# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Ignore missing errorprone annotations from Tink / Guava
-dontwarn com.google.errorprone.annotations.**

# Bouncy Castle Security Provider (required for SMB NTLM MD4/MD5 authentication via JCA reflection)
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# JCIFS-NG (SMB Client)
-keep class jcifs.** { *; }
-dontwarn jcifs.**

# SMBJ (SMB Client & transitive mbassy dependencies)
-keep class com.hierynomus.** { *; }
-dontwarn com.hierynomus.**
-dontwarn net.engio.mbassy.**
-dontwarn javax.el.**

# NanoHTTPD (Local SMB Streaming Proxy)


# jcifs-ng logs via slf4j-api; no binding is bundled (falls back to no-op).
-dontwarn org.slf4j.impl.**
