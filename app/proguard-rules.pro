# Simple Reader R8 / ProGuard rules

# --- PDFBox-Android (Apache-2.0): uses reflection + bundled font/cmap resources ---
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
-dontwarn javax.xml.stream.**
-dontwarn org.apache.**
-dontwarn org.w3c.dom.**
-dontwarn org.xml.sax.**
-dontwarn org.slf4j.**

# --- Room: entities / DAOs are accessed by generated code ---
-keep class com.simpleopen.reader.data.** { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# --- Domain models are serialised by hand (backup JSON) and read via enums ---
-keepclassmembers enum com.simpleopen.reader.** { *; }

# Preserve line numbers for readable stack traces in bug reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
