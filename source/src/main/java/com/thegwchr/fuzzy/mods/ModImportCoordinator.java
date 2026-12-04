package com.thegwchr.fuzzy.mods;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Stream bridge for Android Storage Access Framework callers.
 * The Android layer supplies ContentResolver.openInputStream(uri) and a display name;
 * this core remains free of Android framework dependencies.
 */
public final class ModImportCoordinator {
    private static final long MAX_ARCHIVE_BYTES = 128L * 1024L * 1024L;
    private ModImportCoordinator() {}

    /**
     * Inspects a SAF-selected ZIP without installing or modifying any game files.
     * The staged archive is removed whether inspection succeeds or fails.
     */
    public static ModPackageInspector.Inspection inspectSelectedZip(InputStream selected,
            String displayName, File appPrivateCache) throws IOException {
        if (selected == null) throw new IOException("Selected document stream is unavailable");
        if (displayName == null || !displayName.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            closeQuietly(selected);
            throw new IOException("Choose a ZIP archive");
        }
        File staged = copyToCache(selected, appPrivateCache, "inspect-mod-", ".zip", MAX_ARCHIVE_BYTES);
        try {
            return ModPackageInspector.inspect(staged);
        } finally {
            if (staged.exists() && !staged.delete()) staged.deleteOnExit();
        }
    }

    public static ModInstaller.InstalledMod importZip(InputStream selected,
            String displayName, File appPrivateCache, File modsRoot, String id, String name)
            throws IOException {
        if (selected == null) throw new IOException("Selected document stream is unavailable");
        if (displayName == null || !displayName.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            closeQuietly(selected);
            throw new IOException("Choose a ZIP archive");
        }
        File staged = copyToCache(selected, appPrivateCache, "selected-mod-", ".zip", MAX_ARCHIVE_BYTES);
        try {
            return ModInstaller.installZip(staged, modsRoot, id, name);
        } finally {
            if (staged.exists() && !staged.delete()) staged.deleteOnExit();
        }
    }

    /** Copies a SAF-selected loose file into the app-private import directory. */
    public static File importLooseFile(InputStream selected, String displayName,
            File appPrivateCache, File destinationDirectory) throws IOException {
        if (selected == null) throw new IOException("Selected document stream is unavailable");
        if (!isSafeDisplayName(displayName)) {
            closeQuietly(selected);
            throw new IOException("Invalid document name");
        }
        String lowerName = displayName.toLowerCase(Locale.ROOT);
        String suffix = looseFileSuffix(lowerName);
        if (suffix == null) {
            closeQuietly(selected);
            throw new IOException("Unsupported loose mod file type");
        }
        File staged = copyToCache(selected, appPrivateCache, "selected-file-", suffix,
                LooseFileImporter.MAX_FILE_BYTES);
        try {
            ModInputFormat.Type type = ModInputFormat.detect(staged);
            if (type != ModInputFormat.Type.ASI
                    && type != ModInputFormat.Type.ANDROID_NATIVE_SO
                    && type != ModInputFormat.Type.LOOSE_ASSET) {
                throw new IOException("Unsupported loose mod file type");
            }
            File named = new File(staged.getParentFile(), displayName);
            if (named.exists()) throw new IOException("Temporary filename collision");
            if (!staged.renameTo(named)) throw new IOException("Cannot prepare selected file");
            try {
                return LooseFileImporter.importFile(named, destinationDirectory);
            } finally {
                if (named.exists()) named.delete();
            }
        } finally {
            if (staged.exists()) staged.delete();
        }
    }

    private static String looseFileSuffix(String name) {
        String[] allowed = {".asi", ".so", ".yft", ".ytd", ".ydd", ".ymt", ".meta", ".ydr"};
        for (String suffix : allowed) if (name.endsWith(suffix)) return suffix;
        return null;
    }

    private static boolean isSafeDisplayName(String name) {
        if (name == null || name.length() == 0 || name.length() > 128
                || !name.equals(name.trim()) || name.equals(".") || name.equals("..")
                || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            if (Character.isISOControl(name.charAt(i))) return false;
        }
        return true;
    }

    private static File copyToCache(InputStream selected, File cache, String prefix,
            String suffix, long limit) throws IOException {
        if (cache == null) {
            closeQuietly(selected);
            throw new IOException("Private cache directory is missing");
        }
        if (!cache.exists() && !cache.mkdirs()) {
            closeQuietly(selected);
            throw new IOException("Cannot create private cache directory");
        }
        File root = cache.getCanonicalFile();
        if (!root.isDirectory()) {
            closeQuietly(selected);
            throw new IOException("Private cache path is not a directory");
        }
        final File staged;
        try {
            staged = File.createTempFile(prefix, suffix, root);
        } catch (IOException failure) {
            closeQuietly(selected);
            throw failure;
        }
        long total = 0;
        try (InputStream input = new BufferedInputStream(selected);
             BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(staged))) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > limit) throw new IOException("Selected document exceeds import limit");
                output.write(buffer, 0, read);
            }
            if (total == 0) throw new IOException("Selected document is empty");
        } catch (IOException failure) {
            staged.delete();
            throw failure;
        }
        return staged;
    }

    private static void closeQuietly(InputStream input) {
        try { input.close(); } catch (IOException ignored) {}
    }
}
