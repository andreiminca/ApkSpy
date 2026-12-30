package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CallGraphBuilderTest {
    @Test
    void buildsIncomingOutgoingCrossClassAndRecursiveCalls() {
        String smaliA = """
                .class public Lpkg/Alpha;
                .method public start()V
                    .locals 0
                    invoke-virtual {p0}, Lpkg/Beta;->step()V
                    return-void
                .end method
                """;
        String smaliB = """
                .class public Lpkg/Beta;
                .method public step()V
                    .locals 0
                    invoke-virtual {p0}, Lpkg/Beta;->step()V
                    return-void
                .end method
                """;
        var cg = new CallGraphBuilder();
        cg.indexClass("pkg.Alpha", smaliA);
        cg.indexClass("pkg.Beta", smaliB);

        assertEquals(1, cg.outgoingCalls("pkg.Alpha->start()V").size());
        assertEquals(2, cg.incomingCalls("pkg.Beta->step()V").size());
        assertTrue(cg.detectRecursiveMethods().contains("pkg.Beta->step()V"));
        assertTrue(cg.toDot("pkg.Alpha->start()V", 3).contains("digraph CallGraph"));
    }
}
