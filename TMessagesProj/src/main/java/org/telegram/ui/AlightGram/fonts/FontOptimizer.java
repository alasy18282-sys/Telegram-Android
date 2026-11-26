package org.telegram.ui.AlightGram.fonts;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Validates and optimizes user .ttf / .otf fonts before they are stored.
 *
 * What it does (pure Java, no Android dependencies):
 *  - checks that the file is a real single TrueType/OpenType font (not a .ttc collection, not WOFF) and has the required tables;
 *  - removes tables that are useless on Android: digital signature (DSIG), device metrics caches (hdmx, LTSH, VDMX),
 *    PCL data (PCLT), editor data (FFTM, VTT sources TSI*);
 *  - shrinks the 'post' table to version 3 (drops glyph names — Android never uses them);
 *  - rebuilds the file: tables 4-byte aligned, fresh checksums and head.checkSumAdjustment;
 *  - reads the family name from the 'name' table.
 */
public class FontOptimizer {

    public static final int MAX_INPUT_SIZE = 20 * 1024 * 1024;

    private static final Set<String> DROP_TABLES = new HashSet<>(Arrays.asList(
        "DSIG", "hdmx", "LTSH", "VDMX", "PCLT", "FFTM",
        "TSI0", "TSI1", "TSI2", "TSI3", "TSI4", "TSI5", "TSIV", "TSIP", "TSID", "TSIJ", "TSIB", "TSIC"
    ));

    public static class Result {
        public byte[] data;
        public int originalSize;
        public String familyName;
        public ArrayList<String> removedTables = new ArrayList<>();
    }

    private static class Table implements Comparable<Table> {
        String tag;
        byte[] data;

        @Override
        public int compareTo(Table o) {
            return tag.compareTo(o.tag);
        }
    }

    /** @throws IllegalArgumentException with a human readable reason */
    public static Result optimize(byte[] font) {
        if (font == null || font.length < 12) {
            throw new IllegalArgumentException("файл повреждён или пустой");
        }
        if (font.length > MAX_INPUT_SIZE) {
            throw new IllegalArgumentException("шрифт больше 20 МБ");
        }
        final int sfntVersion = int32(font, 0);
        switch (sfntVersion) {
            case 0x00010000:
            case 0x74727565: // 'true'
            case 0x4F54544F: // 'OTTO'
                break;
            case 0x74746366: // 'ttcf'
                throw new IllegalArgumentException("коллекции шрифтов (.ttc) не поддерживаются — нужен один .ttf");
            case 0x774F4646: // 'wOFF'
            case 0x774F4632: // 'wOF2'
                throw new IllegalArgumentException("это веб-шрифт WOFF — нужен .ttf");
            default:
                throw new IllegalArgumentException("это не файл шрифта .ttf");
        }
        final int numTables = uint16(font, 4);
        if (numTables <= 0 || numTables > 512 || 12 + numTables * 16 > font.length) {
            throw new IllegalArgumentException("файл шрифта повреждён");
        }

        final ArrayList<Table> tables = new ArrayList<>();
        final Set<String> tags = new HashSet<>();
        final Result result = new Result();
        result.originalSize = font.length;
        for (int i = 0; i < numTables; i++) {
            final int record = 12 + i * 16;
            final String tag = new String(font, record, 4, StandardCharsets.ISO_8859_1);
            final long offset = int32(font, record + 8) & 0xFFFFFFFFL;
            final long length = int32(font, record + 12) & 0xFFFFFFFFL;
            if (offset + length > font.length) {
                throw new IllegalArgumentException("файл шрифта повреждён (таблица " + tag.trim() + ")");
            }
            if (!tags.add(tag)) {
                continue;
            }
            if (DROP_TABLES.contains(tag)) {
                result.removedTables.add(tag.trim());
                continue;
            }
            final Table table = new Table();
            table.tag = tag;
            table.data = Arrays.copyOfRange(font, (int) offset, (int) (offset + length));
            tables.add(table);
        }

        for (String required : new String[] { "cmap", "head", "hhea", "hmtx", "maxp" }) {
            if (!tags.contains(required)) {
                throw new IllegalArgumentException("в шрифте нет таблицы " + required);
            }
        }
        final boolean trueType = tags.contains("glyf") && tags.contains("loca");
        if (!trueType && !tags.contains("CFF ") && !tags.contains("CFF2")) {
            throw new IllegalArgumentException("в шрифте нет глифов");
        }

        Table head = null;
        for (Table table : tables) {
            if ("head".equals(table.tag)) {
                head = table;
            } else if ("post".equals(table.tag) && table.data.length > 32 && int32(table.data, 0) != 0x00030000) {
                // glyph names are never used on Android: keep only the 32-byte header, version 3.0
                final byte[] post = Arrays.copyOf(table.data, 32);
                post[0] = 0; post[1] = 3; post[2] = 0; post[3] = 0;
                table.data = post;
                result.removedTables.add("post glyph names");
            } else if ("name".equals(table.tag)) {
                result.familyName = readFamilyName(table.data);
            }
        }
        if (head == null || head.data.length < 54 || int32(head.data, 12) != 0x5F0F3CF5) {
            throw new IllegalArgumentException("файл шрифта повреждён (head)");
        }
        head.data = head.data.clone();
        putInt32(head.data, 8, 0); // checkSumAdjustment is recalculated below

        Collections.sort(tables);
        result.data = build(sfntVersion, tables, head);
        return result;
    }

    private static byte[] build(int sfntVersion, ArrayList<Table> tables, Table head) {
        final int n = tables.size();
        int entrySelector = 0;
        while ((1 << (entrySelector + 1)) <= n) entrySelector++;
        final int searchRange = (1 << entrySelector) * 16;
        final int rangeShift = n * 16 - searchRange;

        int size = 12 + n * 16;
        for (Table t : tables) size += pad4(t.data.length);
        final byte[] out = new byte[size];
        putInt32(out, 0, sfntVersion);
        putUInt16(out, 4, n);
        putUInt16(out, 6, searchRange);
        putUInt16(out, 8, entrySelector);
        putUInt16(out, 10, rangeShift);

        int offset = 12 + n * 16;
        int headOffset = -1;
        for (int i = 0; i < n; i++) {
            final Table t = tables.get(i);
            final int record = 12 + i * 16;
            System.arraycopy(t.tag.getBytes(StandardCharsets.ISO_8859_1), 0, out, record, 4);
            putInt32(out, record + 4, (int) checksum(t.data, 0, t.data.length));
            putInt32(out, record + 8, offset);
            putInt32(out, record + 12, t.data.length);
            System.arraycopy(t.data, 0, out, offset, t.data.length);
            if (t == head) headOffset = offset;
            offset += pad4(t.data.length);
        }
        final long fontSum = checksum(out, 0, out.length);
        putInt32(out, headOffset + 8, (int) ((0xB1B0AFBAL - fontSum) & 0xFFFFFFFFL));
        return out;
    }

    /** nameID 16 (typographic family) → 1 (family); Windows Unicode preferred, Mac Roman as fallback. */
    static String readFamilyName(byte[] name) {
        try {
            if (name.length < 6) return null;
            final int count = uint16(name, 2);
            final int stringOffset = uint16(name, 4);
            String best = null;
            int bestScore = -1;
            for (int i = 0; i < count; i++) {
                final int r = 6 + i * 12;
                if (r + 12 > name.length) break;
                final int platform = uint16(name, r);
                final int encoding = uint16(name, r + 2);
                final int language = uint16(name, r + 4);
                final int nameId = uint16(name, r + 6);
                final int length = uint16(name, r + 8);
                final int off = stringOffset + uint16(name, r + 10);
                if ((nameId != 1 && nameId != 16) || off + length > name.length || length == 0) continue;
                String value;
                int score;
                if (platform == 3 && (encoding == 1 || encoding == 10)) {
                    value = new String(name, off, length, StandardCharsets.UTF_16BE);
                    score = 20 + (language == 0x0419 ? 3 : language == 0x0409 ? 2 : 0);
                } else if (platform == 0) {
                    value = new String(name, off, length, StandardCharsets.UTF_16BE);
                    score = 15;
                } else if (platform == 1 && encoding == 0) {
                    value = new String(name, off, length, StandardCharsets.ISO_8859_1);
                    score = 10;
                } else {
                    continue;
                }
                if (nameId == 16) score += 5;
                value = value.trim();
                if (!value.isEmpty() && score > bestScore) {
                    best = value;
                    bestScore = score;
                }
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    private static int pad4(int len) {
        return (len + 3) & ~3;
    }

    private static long checksum(byte[] data, int offset, int length) {
        long sum = 0;
        final int end = offset + length;
        for (int i = offset; i < end; i += 4) {
            long v = 0;
            for (int j = 0; j < 4; j++) {
                v = (v << 8) | (i + j < end ? (data[i + j] & 0xFF) : 0);
            }
            sum = (sum + v) & 0xFFFFFFFFL;
        }
        return sum;
    }

    private static int int32(byte[] b, int o) {
        return ((b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }

    private static int uint16(byte[] b, int o) {
        return ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF);
    }

    private static void putInt32(byte[] b, int o, int v) {
        b[o] = (byte) (v >>> 24); b[o + 1] = (byte) (v >>> 16); b[o + 2] = (byte) (v >>> 8); b[o + 3] = (byte) v;
    }

    private static void putUInt16(byte[] b, int o, int v) {
        b[o] = (byte) (v >>> 8); b[o + 1] = (byte) v;
    }

    /** Helper used by FontManager. */
    static byte[] readAll(java.io.InputStream in) throws java.io.IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final byte[] buffer = new byte[16384];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > MAX_INPUT_SIZE) {
                throw new IllegalArgumentException("шрифт больше 20 МБ");
            }
        }
        return out.toByteArray();
    }
}
