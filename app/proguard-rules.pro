# App-specific R8 rules. Compose, CameraX, Room, WorkManager and ONNX Runtime
# ship their own consumer rules. Keep the small Java/JNI bridge explicitly.
-keep class ai.onnxruntime.** { *; }
