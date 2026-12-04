package com.thegwchr.fuzzy.mods;

import java.io.File;
import java.io.IOException;
import java.util.Enumeration;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Read-only classifier for GTA V Android mod ZIP files.
 *
 * This class does not extract files, edit RPF archives, change game data, or
 * imply that a detected package can be mounted by the game.
 */
public final class ModPackageInspector {
    public enum Type {
        ADD_ON_DLC,
        LOOSE_ASSETS,
        UNSUPPORTED_ASSETS,
        UNKNOWN
    }

    public static final int MAX_ENTRIES = 4096;
    public static final long MAX_DECLARED_UNCOMPRESSED_BYTES = 512L * 1024L * 1024L;

    public static final class Inspection {
        public final Type type;
        public final int entries;
        public final int supportedAssets;
        public final int unsupportedAssets;
        public final boolean hasDlcRpf;
        public final int dlcRpfCount;
        public final String dlcRpfPath;
        public final String suggestedPackName;
        public final boolean hasPcX64Paths;
        public final String message;

        private Inspection(Type type, int entries, int supportedAssets,
                int unsupportedAssets, boolean hasDlcRpf, int dlcRpfCount,
                String dlcRpfPath, String suggestedPackName, boolean hasPcX64Paths,
                String message) {
            this.type = type;
            this.entries = entries;
            this.supportedAssets = supportedAssets;
            this.unsupportedAssets = unsupportedAssets;
            this.hasDlcRpf = hasDlcRpf;
            this.dlcRpfCount = dlcRpfCount;
            this.dlcRpfPath = dlcRpfPath;
            this.suggestedPackName = suggestedPackName;
            this.hasPcX64Paths = hasPcX64Paths;
            this.message = message;
        }
    }

    private ModPackageInspector() {}

    /** Inspects ZIP directory metadata only; archive contents are never extracted. */
    public static Inspection inspect(File archive) throws IOException {
        if (archive == null || !archive.isFile() || !archive.canRead()) {
            throw new IOException("Archive is not readable");
        }
        if (!archive.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw new IOException("Only ZIP archives can be inspected");
        }

        int count = 0;
        int supported = 0;
        int unsupported = 0;
        long declaredBytes = 0;
        String dlcPath = null;
        int dlcCount = 0;
        boolean x64 = false;
        Set<String> seenPaths = new HashSet<String>();

        try (ZipFile zip = new ZipFile(archive)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (++count > MAX_ENTRIES) throw new IOException("Archive has too many entries");
                String path = safePath(entry.getName());
                String normalized = path.toLowerCase(Locale.ROOT);
                if (!seenPaths.add(normalized)) throw new IOException("Duplicate archive entry path");
                if (entry.isDirectory()) continue;
                long size = entry.getSize();
                if (size > 0) {
                    declaredBytes += size;
                    if (declaredBytes > MAX_DECLARED_UNCOMPRESSED_BYTES) {
                        throw new IOException("Archive declares too much uncompressed data");
                    }
                }

                String lower = path.toLowerCase(Locale.ROOT);
                String[] parts = lower.split("/");
                String file = parts[parts.length - 1];
                if ("dlc.rpf".equals(file)) { dlcCount++; if (dlcPath == null) dlcPath = path; }
                if (lower.startsWith("x64/") || lower.contains("/x64/")) x64 = true;

                String extension = extension(file);
                if (isSupportedAsset(extension)) supported++;
                else if (".ydr".equals(extension)) unsupported++;
            }
        }

        Type type;
        String message;
        boolean dlc = dlcCount == 1 && isCanonicalDlcPath(dlcPath);
        if (dlcCount > 1) {
            type = Type.UNKNOWN;
            message = "Multiple dlc.rpf files found; package layout is ambiguous.";
        } else if (dlc) {
            type = Type.ADD_ON_DLC;
            message = "Add-on DLC archive detected; installation and game compatibility are not verified.";
        } else if (dlcCount == 1) {
            type = Type.UNKNOWN;
            message = "dlc.rpf is not under a dlcpacks/<name>/ directory; package layout is unsupported.";
        } else if (supported > 0) {
            type = Type.LOOSE_ASSETS;
            message = "Supported loose asset files detected; a compatible DLC pack has not been built.";
        } else if (unsupported > 0) {
            type = Type.UNSUPPORTED_ASSETS;
            message = "Only unsupported .ydr assets were recognized; no import was performed.";
        } else {
            type = Type.UNKNOWN;
            message = "No supported GTA V mod structure was recognized.";
        }
        String packName = dlc ? suggestedPackName(dlcPath) : null;
        return new Inspection(type, count, supported, unsupported, dlc, dlcCount,
                dlcPath, packName, x64, message);
    }

    private static String safePath(String value) throws IOException {
        if (value == null || value.length() == 0 || value.indexOf('\\') >= 0
                || value.startsWith("/") || value.indexOf(':') >= 0) {
            throw new IOException("Unsafe archive entry path");
        }
        String[] parts = value.split("/", -1);
        for (String part : parts) {
            if (part.length() == 0 || ".".equals(part) || "..".equals(part)) {
                throw new IOException("Unsafe archive entry path");
            }
        }
        return value;
    }

    private static boolean isCanonicalDlcPath(String dlcPath) {
        String[] parts = dlcPath.split("/");
        return parts.length == 3 && "dlcpacks".equalsIgnoreCase(parts[0])
                && parts[1].matches("[A-Za-z0-9_-]{1,64}") && "dlc.rpf".equalsIgnoreCase(parts[2]);
    }

    private static String suggestedPackName(String dlcPath) {
        String[] parts = dlcPath.split("/");
        if (parts.length >= 3 && "dlcpacks".equalsIgnoreCase(parts[parts.length - 3])) {
            return parts[parts.length - 2];
        }
        if (parts.length >= 2) return parts[parts.length - 2];
        return null;
    }

    private static String extension(String file) {
        int dot = file.lastIndexOf('.');
        return dot < 0 ? "" : file.substring(dot);
    }

    private static boolean isSupportedAsset(String extension) {
        return ".yft".equals(extension) || ".ytd".equals(extension)
                || ".ydd".equals(extension) || ".ymt".equals(extension)
                || ".meta".equals(extension);
    }
}
