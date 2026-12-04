package com.thegwchr.fuzzy.mods;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Safe ZIP importer for user-selected Android mod packages.
 *
 * Imported files are stored separately from executable Lua packages. This class
 * does not execute ASI/native libraries or claim that imported files are loaded by GTA.
 */
public final class ModInstaller {
    public static final int MAX_ENTRIES = 2048;
    public static final long MAX_ENTRY_BYTES = 64L * 1024L * 1024L;
    public static final long MAX_TOTAL_BYTES = 128L * 1024L * 1024L;
    private static final int BUFFER_SIZE = 8192;

    public static final class InstalledMod {
        public final String id;
        public final String name;
        public final File directory;
        public final int files;
        public final boolean enabled;
        private InstalledMod(String id, String name, File directory, int files, boolean enabled) {
            this.id = id;
            this.name = name;
            this.directory = directory;
            this.files = files;
            this.enabled = enabled;
        }
    }

    private ModInstaller() {}

    /**
     * Extracts a ZIP into a fresh child directory. The caller must obtain the archive
     * through Android's document picker and pass an app-private destination directory.
     */
    public static InstalledMod installZip(File archive, File modsRoot, String id, String name)
            throws IOException {
        if (archive == null || !archive.isFile() || !archive.canRead()) {
            throw new IOException("Archive is not readable");
        }
        if (!archive.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) {
            throw new IOException("Only ZIP archives are supported by this installer");
        }
        validateId(id);
        if (name == null || name.trim().length() == 0 || name.trim().length() > 80) {
            throw new IllegalArgumentException("Invalid mod name");
        }
        if (!modsRoot.exists() && !modsRoot.mkdirs()) throw new IOException("Cannot create mods directory");
        File root = modsRoot.getCanonicalFile();
        if (!root.isDirectory()) throw new IOException("Mods path is not a directory");

        File target = new File(root, id).getCanonicalFile();
        if (!isInside(root, target) || target.exists()) throw new IOException("Mod ID already exists or is unsafe");
        File staging = new File(root, "." + id + ".installing").getCanonicalFile();
        if (!isInside(root, staging) || staging.exists()) throw new IOException("Install staging path already exists");
        if (!staging.mkdir()) throw new IOException("Cannot create install staging directory");

        int fileCount = 0;
        int entryCount = 0;
        long totalBytes = 0;
        Set<String> seenPaths = new HashSet<String>();
        try (ZipInputStream input = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            byte[] buffer = new byte[BUFFER_SIZE];
            while ((entry = input.getNextEntry()) != null) {
                if (++entryCount > MAX_ENTRIES) throw new IOException("Archive has too many entries");
                File output = resolveEntry(staging, entry.getName());
                String normalizedPath = entry.getName().toLowerCase(java.util.Locale.ROOT);
                if (entry.isDirectory() && normalizedPath.endsWith("/")) {
                    normalizedPath = normalizedPath.substring(0, normalizedPath.length() - 1);
                }
                if (!seenPaths.add(normalizedPath)) throw new IOException("Duplicate archive path");
                if (entry.isDirectory()) {
                    if (output.exists() && !output.isDirectory()) throw new IOException("Conflicting archive path");
                    if (!output.exists() && !output.mkdirs()) throw new IOException("Cannot create archive directory");
                } else {
                    File parent = output.getParentFile();
                    if (parent == null || (!parent.exists() && !parent.mkdirs())) {
                        throw new IOException("Cannot create archive parent directory");
                    }
                    if (output.exists()) throw new IOException("Duplicate archive path");
                    long entryBytes = 0;
                    try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(output))) {
                        int read;
                        while ((read = input.read(buffer)) != -1) {
                            entryBytes += read;
                            totalBytes += read;
                            if (entryBytes > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                throw new IOException("Archive exceeds extraction size limit");
                            }
                            out.write(buffer, 0, read);
                        }
                    }
                    fileCount++;
                }
                input.closeEntry();
            }
        } catch (IOException | RuntimeException failure) {
            deleteTree(staging);
            throw failure;
        }

        if (fileCount == 0) {
            deleteTree(staging);
            throw new IOException("Archive contains no files");
        }

        Properties metadata = new Properties();
        metadata.setProperty("id", id);
        metadata.setProperty("name", name.trim());
        metadata.setProperty("source", archive.getName());
        metadata.setProperty("files", Integer.toString(fileCount));
        File metadataFile = new File(staging, "install.properties");
        try (FileOutputStream output = new FileOutputStream(metadataFile)) {
            metadata.store(output, "Imported mod metadata");
        } catch (IOException failure) {
            deleteTree(staging);
            throw failure;
        }
        if (!staging.renameTo(target)) {
            deleteTree(staging);
            throw new IOException("Cannot finalize mod installation");
        }
        return new InstalledMod(id, name.trim(), target, fileCount, false);
    }

    /** Lists imported packages and their enabled state. */
    public static List<InstalledMod> list(File modsRoot) throws IOException {
        if (!modsRoot.exists() && !modsRoot.mkdirs()) throw new IOException("Cannot create mods directory");
        File root = modsRoot.getCanonicalFile();
        File[] children = root.listFiles();
        if (children == null) throw new IOException("Cannot list mods directory");
        List<InstalledMod> result = new ArrayList<InstalledMod>();
        for (File child : children) {
            if (!child.isDirectory() || child.getName().startsWith(".")) continue;
            File canonical = child.getCanonicalFile();
            if (!isInside(root, canonical)) continue;
            File metadataFile = new File(canonical, "install.properties");
            if (!metadataFile.isFile() || metadataFile.length() > 16 * 1024) continue;
            Properties metadata = new Properties();
            try (InputStream input = new BufferedInputStream(new FileInputStream(metadataFile))) {
                metadata.load(input);
            }
            String id = metadata.getProperty("id", "");
            String name = metadata.getProperty("name", id);
            int files;
            try { files = Integer.parseInt(metadata.getProperty("files", "0")); }
            catch (NumberFormatException ignored) { files = 0; }
            if (child.getName().equals(id) && isValidId(id)) {
                result.add(new InstalledMod(id, name, canonical, files,
                        new File(canonical, ".enabled").isFile()));
            }
        }
        Collections.sort(result, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return Collections.unmodifiableList(result);
    }

    public static void setEnabled(File modsRoot, String id, boolean enabled) throws IOException {
        File directory = findInstalled(modsRoot, id);
        File marker = new File(directory, ".enabled");
        if (enabled) {
            if (!marker.exists() && !marker.createNewFile()) throw new IOException("Cannot enable mod");
        } else if (marker.exists() && !marker.delete()) {
            throw new IOException("Cannot disable mod");
        }
    }

    public static void uninstall(File modsRoot, String id) throws IOException {
        File directory = findInstalled(modsRoot, id);
        if (!deleteTree(directory)) throw new IOException("Cannot completely remove mod");
    }

    private static File findInstalled(File modsRoot, String id) throws IOException {
        validateId(id);
        if (modsRoot == null) throw new IOException("Mods directory is unavailable");
        File root = modsRoot.getCanonicalFile();
        if (!root.isDirectory()) throw new IOException("Mods path is not a directory");
        File directory = new File(root, id).getCanonicalFile();
        if (!isInside(root, directory) || !directory.isDirectory()) {
            throw new IOException("Installed mod not found");
        }

        File metadataFile = new File(directory, "install.properties").getCanonicalFile();
        if (!isInside(directory, metadataFile) || !metadataFile.isFile()
                || metadataFile.length() <= 0 || metadataFile.length() > 16 * 1024) {
            throw new IOException("Installed mod metadata is missing or invalid");
        }
        Properties metadata = new Properties();
        try (InputStream input = new BufferedInputStream(new FileInputStream(metadataFile))) {
            metadata.load(input);
        }
        if (!id.equals(metadata.getProperty("id"))
                || metadata.getProperty("name") == null
                || metadata.getProperty("name").trim().length() == 0) {
            throw new IOException("Installed mod metadata does not match its directory");
        }
        return directory;
    }

    private static File resolveEntry(File root, String name) throws IOException {
        if (name == null || name.length() == 0 || name.indexOf(92) >= 0
                || name.startsWith("/") || name.indexOf(':') >= 0) {
            throw new IOException("Unsafe archive entry path");
        }
        String normalizedName = name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        String[] parts = normalizedName.split("/", -1);
        for (String part : parts) {
            if (part.length() == 0 || ".".equals(part) || "..".equals(part)) {
                
                throw new IOException("Unsafe archive entry path");
            }
        }
        File output = new File(root, name).getCanonicalFile();
        if (!isInside(root, output)) throw new IOException("Archive entry escapes destination");
        return output;
    }

    private static boolean deleteTree(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) return false;
            for (File child : children) if (!deleteTree(child)) return false;
        }
        return !file.exists() || file.delete();
    }

    private static void validateId(String id) {
        if (!isValidId(id)) throw new IllegalArgumentException("Mod ID must use lowercase letters, digits, '-' or '_'");
    }

    private static boolean isValidId(String id) {
        if (id == null || id.length() == 0 || id.length() > 48) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!(c >= 'a' && c <= 'z') && !(c >= '0' && c <= '9') && c != '-' && c != '_') return false;
        }
        return true;
    }

    private static boolean isInside(File parent, File child) throws IOException {
        String prefix = parent.getCanonicalPath() + File.separator;
        return child.getCanonicalPath().startsWith(prefix);
    }
}
