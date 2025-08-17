# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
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

# ——————————————————————————————————————————————————————————————————
# Keep Room’s generated code so DAO queries actually run in release
# ——————————————————————————————————————————————————————————————————

# Keep your database implementation
-keep class com.example.common.data.AppCommonDatabase_Impl { *; }

# Keep all your DAOs
-keep class com.example.common.data.dao.* { *; }

# Keep all your @Entity classes
-keep class com.example.common.data.entities.* { *; }

# Keep Room’s annotations and base classes
-keep @androidx.room.* class *
-keep class androidx.room.RoomDatabase { *; }
