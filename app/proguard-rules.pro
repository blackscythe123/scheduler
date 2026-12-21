# The launcher calls the feed binder by its AIDL descriptor.
-keep class com.google.android.libraries.launcherclient.** { *; }
# Saved file: kotlinx.serialization keeps generated serializers via its own rules; keep enum names stable.
-keepclassmembers enum app.planner.core.** { *; }
