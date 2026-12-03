# PDFBox (Android port) loads glyph lists, fonts and filters by reflection / resources.
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
-dontwarn javax.xml.stream.**
-dontwarn org.jsoup.**
