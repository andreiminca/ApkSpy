package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FridaHookGeneratorTest {
    @Test
    void generatesHookWithOverloadArgumentsAndReturnLogging() {
        String hook = FridaHookGenerator.fromSmaliMethod(
                "com.example.AuthManager",
                ".method public final verify(Ljava/lang/String;I[B)Z");
        assertTrue(hook.contains("Java.use(\"com.example.AuthManager\")"));
        assertTrue(hook.contains(".overload('java.lang.String', 'int', '[B')"));
        assertTrue(hook.contains("function (arg0, arg1, arg2)"));
        assertTrue(hook.contains("return ret;"));
    }

    @Test
    void generatesConstructorAndVoidHook() {
        String hook = FridaHookGenerator.fromSmaliMethod(
                "com.example.Client",
                ".method public constructor <init>(Ljava/lang/String;)V");
        assertTrue(hook.contains("[\"$init\"].overload('java.lang.String')"));
        assertFalse(hook.contains("return ret;"));
    }

    @Test
    void generatesLiveReturnOverrideScript() {
        String script = FridaHookGenerator.overrideReturn(
                "com.example.LicenseCheck",
                ".method public isPro()Z",
                "true");
        assertTrue(script.contains("[ApkSpy Override] com.example.LicenseCheck.isPro -> true"));
        assertTrue(script.contains("return true;"));
    }
}
