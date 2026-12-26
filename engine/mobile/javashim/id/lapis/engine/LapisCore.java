package id.lapis.engine;

/**
 * Shim agar AAR cocok dengan kontrak NativeEngine Kotlin:
 * kelas `id.lapis.engine.LapisCore` dengan Start/Stop statis.
 * Implementasi sebenarnya ada di kelas hasil gomobile `id.lapis.engine.Engine`.
 */
public final class LapisCore {
    private LapisCore() {}

    public static void Start(String profileJSON, String settingsJSON, int socksPort, Listener listener) throws Exception {
        Engine.start(profileJSON, settingsJSON, socksPort, listener);
    }

    public static void Stop() throws Exception {
        Engine.stop();
    }

    public static String Version() {
        return Engine.version();
    }
}
