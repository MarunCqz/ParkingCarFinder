# App-specific R8 rules. Compose, CameraX, Room and WorkManager ship their own
# consumer rules; Tesseract's JNI bridge is kept explicitly below.

# Tesseract4Android calls its native methods by their stable JNI names. Do not
# rename or remove those bridge classes in the optimized demo package.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
