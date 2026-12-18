# Preserve source file and line numbers for Google Play Console crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep AndroidManifest entrypoints
-keep public class com.lolerco.oledoro.OledoroApp
-keep public class com.lolerco.oledoro.ui.MainActivity
-keep public class com.lolerco.oledoro.service.TimerForegroundService
