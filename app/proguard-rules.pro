# Keep native methods
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep DSP classes that use JNI
-keep class th.in.jane.sinadmeter.dsp.KissFFTNative { *; }

# Keep audio classes
-keep class th.in.jane.sinadmeter.audio.** { *; }

# Keep Compose stability for performance
-keep class th.in.jane.sinadmeter.ui.** { *; }

# Keep line numbers for crash reporting
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
