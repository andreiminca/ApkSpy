package dev.apkjadx.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Pure-Java ELF32/ELF64 dynamic symbol parser for mapping native .so JNI exports back to Java methods. */
public final class ElfSymbolScanner {
    public record JniSymbol(String rawSymbol, String javaClass, String javaMethod, boolean isJni) {}

    private static final int SHT_DYNSYM = 11;

    private ElfSymbolScanner() {}

    public static List<JniSymbol> scan(byte[] elfBytes) {
        if (elfBytes == null || elfBytes.length < 52) return List.of();
        if (elfBytes[0] != 0x7F || elfBytes[1] != 'E' || elfBytes[2] != 'L' || elfBytes[3] != 'F') {
            return List.of();
        }
        int elfClass = elfBytes[4] & 0xFF; // 1 = 32-bit, 2 = 64-bit
        int elfData = elfBytes[5] & 0xFF;  // 1 = LE, 2 = BE
        if ((elfClass != 1 && elfClass != 2) || (elfData != 1 && elfData != 2)) {
            return List.of();
        }

        ByteBuffer buf = ByteBuffer.wrap(elfBytes).order(elfData == 1 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        long shOff = elfClass == 2 ? buf.getLong(40) : Integer.toUnsignedLong(buf.getInt(32));
        int shEntSize = Short.toUnsignedInt(buf.getShort(elfClass == 2 ? 58 : 46));
        int shNum = Short.toUnsignedInt(buf.getShort(elfClass == 2 ? 60 : 48));
        if (shOff <= 0 || shEntSize <= 0 || shNum <= 0 || shOff + (long) shEntSize * shNum > elfBytes.length) {
            return List.of();
        }

        List<JniSymbol> out = new ArrayList<>();
        for (int i = 0; i < shNum; i++) {
            int off = (int) (shOff + (long) i * shEntSize);
            int type = buf.getInt(off + 4);
            if (type != SHT_DYNSYM) continue;

            long symOff = elfClass == 2 ? buf.getLong(off + 24) : Integer.toUnsignedLong(buf.getInt(off + 16));
            long symSize = elfClass == 2 ? buf.getLong(off + 32) : Integer.toUnsignedLong(buf.getInt(off + 20));
            int link = buf.getInt(off + (elfClass == 2 ? 40 : 24));
            long symEntSize = elfClass == 2 ? buf.getLong(off + 56) : Integer.toUnsignedLong(buf.getInt(off + 36));
            if (symEntSize <= 0 || link < 0 || link >= shNum) continue;

            int strHdrOff = (int) (shOff + (long) link * shEntSize);
            long strOff = elfClass == 2 ? buf.getLong(strHdrOff + 24) : Integer.toUnsignedLong(buf.getInt(strHdrOff + 16));
            long strSize = elfClass == 2 ? buf.getLong(strHdrOff + 32) : Integer.toUnsignedLong(buf.getInt(strHdrOff + 20));
            if (symOff < 0 || symOff + symSize > elfBytes.length || strOff < 0 || strOff + strSize > elfBytes.length) {
                continue;
            }

            long count = symSize / symEntSize;
            for (long s = 0; s < count; s++) {
                int entry = (int) (symOff + s * symEntSize);
                int nameIdx = buf.getInt(entry);
                int info = elfBytes[entry + (elfClass == 2 ? 4 : 12)] & 0xFF;
                int shndx = Short.toUnsignedInt(buf.getShort(entry + (elfClass == 2 ? 6 : 14)));
                int bind = info >> 4;
                if (shndx == 0 || (bind != 1 && bind != 2) || nameIdx <= 0 || nameIdx >= strSize) continue;

                String name = readCString(elfBytes, (int) strOff + nameIdx, (int) (strOff + strSize));
                if (name.isEmpty()) continue;
                out.add(decodeJni(name));
            }
        }
        return out;
    }

    public static JniSymbol decodeJni(String raw) {
        if (!raw.startsWith("Java_")) {
            return new JniSymbol(raw, "", "", false);
        }
        String rest = raw.substring(5);
        int overloadIdx = rest.indexOf("__");
        if (overloadIdx > 0) {
            rest = rest.substring(0, overloadIdx);
        }
        int lastSep = rest.lastIndexOf('_');
        if (lastSep <= 0) {
            return new JniSymbol(raw, "", rest, true);
        }
        String cls = unmangleJni(rest.substring(0, lastSep)).replace('_', '.');
        String mth = unmangleJni(rest.substring(lastSep + 1));
        return new JniSymbol(raw, cls, mth, true);
    }

    private static String unmangleJni(String s) {
        return s.replace("_1", "_").replace("_00024", "$");
    }

    private static String readCString(byte[] data, int start, int limit) {
        int end = start;
        while (end < limit && data[end] != 0) end++;
        return new String(data, start, end - start, StandardCharsets.UTF_8);
    }
}
