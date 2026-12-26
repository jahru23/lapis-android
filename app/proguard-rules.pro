# Dipakai saat R8/minify diaktifkan (sekarang masih OFF — lihat app/build.gradle.kts).
# Jaga kelas yang dimuat via reflection (Go AAR gomobile) dan JNI.

# NativeEngine (reflection ke LapisCore Go) + model/engine bridge
-keep class id.lapis.vpn.engine.** { *; }
-keep class id.lapis.vpn.core.** { *; }

# gomobile runtime + kelas Go AAR (dimuat NativeEngine via reflection:
# Class.forName("id.lapis.engine.LapisCore"/"Listener"), method Start/start)
-keep class gobind.** { *; }
-keep class go.** { *; }
-keep class id.lapis.engine.** { *; }
-dontwarn id.lapis.engine.**
-dontwarn go.**

# JNI hev-socks5-tunnel + VpnService entry points (dideklarasikan di manifest)
-keep class * extends android.net.VpnService { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
