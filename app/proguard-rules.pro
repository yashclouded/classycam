# MediaPipe's protobuf lite runtime looks up message fields by their original names.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}

# Native packet and exception callbacks use Java names and signatures.
-keep class com.google.mediapipe.framework.Packet* { *; }
-keep class com.google.mediapipe.framework.ProtoUtil$SerializedMessage { *; }
-keep class com.google.mediapipe.framework.MediaPipeException { *; }

# MediaPipe's Flogger locates its caller by walking the Java stack.
-keep,allowshrinking class com.google.common.flogger.** { *; }
