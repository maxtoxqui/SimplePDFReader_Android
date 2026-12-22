# Add project specific ProGuard rules here.
# Keep PDFBox-Android resources and reflection classes intact for release builds
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
