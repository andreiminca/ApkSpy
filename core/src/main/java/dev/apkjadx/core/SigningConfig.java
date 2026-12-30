package dev.apkjadx.core;

import java.nio.file.Path;

/** Configuration for APK alignment, signing, and output destination. */
public record SigningConfig(
        Path keystore,
        String storePassword,
        String alias,
        String keyPassword,
        Path output,
        boolean v1,
        boolean v2,
        boolean v3,
        boolean align,
        String adbDevice,
        boolean makeDebuggable,
        boolean trustUserCa,
        boolean fastDexOnly) {

    public SigningConfig(Path keystore, String storePassword, String alias, String keyPassword,
                         Path output, boolean v1, boolean v2, boolean v3, boolean align) {
        this(keystore, storePassword, alias, keyPassword, output, v1, v2, v3, align, null, false, false, false);
    }

    public SigningConfig(Path keystore, String storePassword, String alias, String keyPassword,
                         Path output, boolean v1, boolean v2, boolean v3, boolean align, String adbDevice) {
        this(keystore, storePassword, alias, keyPassword, output, v1, v2, v3, align, adbDevice, false, false, false);
    }

    public SigningConfig(Path keystore, String storePassword, String alias, String keyPassword,
                         Path output, boolean v1, boolean v2, boolean v3, boolean align,
                         String adbDevice, boolean makeDebuggable, boolean trustUserCa) {
        this(keystore, storePassword, alias, keyPassword, output, v1, v2, v3, align, adbDevice, makeDebuggable, trustUserCa, false);
    }

    public static Path defaultDebugKeystore() {
        return Path.of(System.getProperty("user.home"), ".apkstudio", "debug.jks");
    }

    public static SigningConfig defaultDebug() {
        return new SigningConfig(defaultDebugKeystore(), "android", "debug", "android", null, true, true, true, true, null, false, false, false);
    }
}
