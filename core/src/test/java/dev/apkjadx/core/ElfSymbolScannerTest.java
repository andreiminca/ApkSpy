package dev.apkjadx.core;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class ElfSymbolScannerTest {
    @Test
    void parsesElf64DynamicJniSymbols() {
        String sym1Name = "Java_com_example_NativeBridge_verifyToken__Ljava_lang_String_2";
        byte[] dynstr = ("\0" + sym1Name + "\0nativeHelper\0").getBytes(StandardCharsets.UTF_8);

        // ELF64 header (64) + 3 Section headers (3 * 64 = 192) + 3 Elf64_Sym (3 * 24 = 72) + dynstr
        int shOff = 64;
        int dynsymOff = shOff + 192;
        int dynstrOff = dynsymOff + 72;
        int total = dynstrOff + dynstr.length;
        ByteBuffer buf = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);

        // ELF64 Magic + header
        buf.put(0, (byte) 0x7F).put(1, (byte) 'E').put(2, (byte) 'L').put(3, (byte) 'F');
        buf.put(4, (byte) 2); // ELFCLASS64
        buf.put(5, (byte) 1); // ELFDATA2LSB
        buf.putLong(40, shOff);
        buf.putShort(58, (short) 64);
        buf.putShort(60, (short) 3);

        // Section 1: SHT_DYNSYM (type 11), link = 2 (.dynstr)
        int s1 = shOff + 64;
        buf.putInt(s1 + 4, 11);
        buf.putLong(s1 + 24, dynsymOff);
        buf.putLong(s1 + 32, 72);
        buf.putInt(s1 + 40, 2);
        buf.putLong(s1 + 56, 24);

        // Section 2: SHT_STRTAB (type 3)
        int s2 = shOff + 128;
        buf.putInt(s2 + 4, 3);
        buf.putLong(s2 + 24, dynstrOff);
        buf.putLong(s2 + 32, dynstr.length);

        // Symbol 1: Java_com_example_NativeBridge_verifyToken__Ljava_lang_String_2 (STB_GLOBAL=1, shndx=1)
        int sym1 = dynsymOff + 24;
        buf.putInt(sym1, 1);
        buf.put(sym1 + 4, (byte) (1 << 4 | 2));
        buf.putShort(sym1 + 6, (short) 1);

        // Symbol 2: nativeHelper
        int sym2 = dynsymOff + 48;
        buf.putInt(sym2, sym1Name.length() + 2);
        buf.put(sym2 + 4, (byte) (1 << 4 | 2));
        buf.putShort(sym2 + 6, (short) 1);

        buf.position(dynstrOff);
        buf.put(dynstr);

        var syms = ElfSymbolScanner.scan(buf.array());
        assertEquals(2, syms.size());
        assertTrue(syms.get(0).isJni());
        assertEquals("com.example.NativeBridge", syms.get(0).javaClass());
        assertEquals("verifyToken", syms.get(0).javaMethod());
        assertFalse(syms.get(1).isJni());
        assertEquals("nativeHelper", syms.get(1).rawSymbol());
    }
}
