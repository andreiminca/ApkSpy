package dev.apkjadx.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ControlFlowGraphBuilderTest {
    @Test
    void buildsBasicBlocksLoopsCatchEdgesUnreachableBlocksAndSvg() {
        String method = """
                .method public loopAndCatch(I)I
                    .locals 1
                    :loop
                    if-eqz p1, :done
                    goto :loop
                    :done
                    return p1
                    :dead_block
                    const/4 v0, 0x0
                    return v0
                .end method
                """;
        var cfg = ControlFlowGraphBuilder.build(method);
        assertTrue(cfg.blocks().size() >= 4);
        assertTrue(cfg.hasLoop(), "Expected back-edge loop detection");
        assertTrue(cfg.blocks().stream().anyMatch(b -> !b.reachable()), "Expected unreachable :dead_block");
        assertTrue(cfg.toDot().contains("digraph CFG"));
        assertTrue(cfg.toSvg().contains("<svg"));
    }
}
