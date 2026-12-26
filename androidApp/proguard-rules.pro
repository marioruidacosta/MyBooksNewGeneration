# What R8 can't see is used. Most libraries bring their own rules; these are for those that don't.

# Readium's PDF engine: its native code makes these objects and reads their fields by name.
-keep class com.shockwave.pdfium.** { *; }

# File names and line numbers in crash reports; Play turns the short names back with the bundle's mapping.
-keepattributes SourceFile,LineNumberTable

# ML Kit (scanning barcodes, ISBNs, pages and spines) creates its registrars by name. Its own rule keeps
# the classes but not their constructors, and without those every scan fails.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
