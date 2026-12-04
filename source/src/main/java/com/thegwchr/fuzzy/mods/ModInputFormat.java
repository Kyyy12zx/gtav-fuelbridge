package com.thegwchr.fuzzy.mods;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Enumeration;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Identifies mod input containers and loose files without installing or executing them. */
public final class ModInputFormat {
    public enum Type { ZIP, RAR4, RAR5, OIV, ASI, ANDROID_NATIVE_SO, LOOSE_ASSET, UNKNOWN }

    private ModInputFormat() {}

    public static Type detect(File file) throws IOException {
        if (file == null || !file.isFile() || !file.canRead()) {
            throw new IOException("Selected file is not readable");
        }
        String name = file.getName().toLowerCase(Locale.ROOT);
        byte[] header = new byte[8];
        int length;
        try (FileInputStream input = new FileInputStream(file)) {
            length = input.read(header);
        }
        if (name.endsWith(".rar")) {
            if (startsWith(header, length, new byte[] {0x52, 0x61, 0x72, 0x21, 0x1a, 0x07, 0x00})) return Type.RAR4;
            if (startsWith(header, length, new byte[] {0x52, 0x61, 0x72, 0x21, 0x1a, 0x07, 0x01, 0x00})) return Type.RAR5;
            throw new IOException("RAR extension does not contain a recognized RAR signature");
        }
        if (name.endsWith(".zip") || name.endsWith(".oiv")) {
            if (!startsWith(header, length, new byte[] {0x50, 0x4b, 0x03, 0x04})
                    && !startsWith(header, length, new byte[] {0x50, 0x4b, 0x05, 0x06})
                    && !startsWith(header, length, new byte[] {0x50, 0x4b, 0x07, 0x08})) {
                throw new IOException("File extension does not match a ZIP container");
            }
            if (name.endsWith(".oiv")) return containsAssemblyXml(file) ? Type.OIV : Type.UNKNOWN;
            return Type.ZIP;
        }
        if (name.endsWith(".asi")) return Type.ASI;
        if (name.endsWith(".so")) return Type.ANDROID_NATIVE_SO;
        if (isLooseAsset(name)) return Type.LOOSE_ASSET;
        return Type.UNKNOWN;
    }

    private static boolean containsAssemblyXml(File file) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String path = entries.nextElement().getName().toLowerCase(Locale.ROOT);
                if ("assembly.xml".equals(path) || path.endsWith("/assembly.xml")) return true;
            }
        }
        return false;
    }

    private static boolean startsWith(byte[] actual, int length, byte[] signature) {
        if (length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) if (actual[i] != signature[i]) return false;
        return true;
    }

    private static boolean isLooseAsset(String name) {
        return name.endsWith(".yft") || name.endsWith(".ytd") || name.endsWith(".ydd")
                || name.endsWith(".ymt") || name.endsWith(".meta") || name.endsWith(".ydr");
    }
}
