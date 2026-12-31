package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MappingImporterTest {
    @Test
    void parsesProguardAndTinyV2Mappings() {
        String pg = """
                com.example.AuthManager -> a.b.c:
                    java.lang.String apiKey -> a
                    10:25:boolean verifyToken(java.lang.String) -> b
                """;
        var set = MappingImporter.parseProguard(pg);
        assertEquals("com.example.AuthManager", set.classes().get("a.b.c"));
        assertEquals("verifyToken", set.methods().get("com.example.AuthManager.b"));
        assertEquals("apiKey", set.fields().get("com.example.AuthManager.a"));

        String tiny = "tiny\t2\t0\tobf\tdeobf\nc\ta/b/c\tcom/example/AuthManager\n\tm\t()V\ta\tinit\n\tf\tI\tb\tcount\n";
        var tSet = MappingImporter.parseTinyV2(tiny);
        assertEquals("com.example.AuthManager", tSet.classes().get("a.b.c"));
        assertEquals("init", tSet.methods().get("com.example.AuthManager.a"));
        assertEquals("count", tSet.fields().get("com.example.AuthManager.b"));
    }
}
