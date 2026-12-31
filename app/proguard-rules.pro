# MapLibre kendi kurallarını AAR içinde getiriyor; ek olarak yerel (JNI) çağrılar için sınıfları koru.
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**

# Gösterge paketi yükleyicisi: ADB kabuğunda app_process ile adıyla başlatılıyor.
-keep class app.pano.launcher.cluster.PackageTool { public static void main(java.lang.String[]); }

# Bildirim dinleyicisi manifest'ten adıyla başlatılıyor.
-keep class app.pano.launcher.media.MediaListenerService { *; }
