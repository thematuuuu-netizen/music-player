# stack traceهای قابل‌خواندن در systrace و crash
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
# Keep the sampler's class NAME: Qwea0GlassHost filters its runnables by class name
# (startsWith BackdropLuminanceMeter); R8 renaming breaks the filter in release and
# the 350ms idle polling turns back ON. ** covers the inner tick$1 class the filter sees.
-keepnames class com.example.liquidglass.BackdropLuminanceMeter**
