package hev.htproxy;

/**
 * Binding Java untuk JNI bawaan hev-socks5-tunnel (src/hev-jni.c).
 * Nama paket/kelas dan signature native harus sama persis dengan yang didaftarkan
 * lewat JNI_OnLoad (PKGNAME=hev/htproxy, CLSNAME=TProxyService).
 */
public final class TProxyService {
    private TProxyService() {
    }

    static {
        System.loadLibrary("hev-socks5-tunnel");
    }

    public static native boolean TProxyStartService(String configPath, int fd);

    public static native boolean TProxyStopService();

    public static native boolean TProxyIsRunning();

    public static native long[] TProxyGetStats();
}
