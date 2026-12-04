package com.thegwchr.fuzzy.mods;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

/**
 * Read-only catalog for Android-native script packages.
 *
 * This class discovers and validates packages; it deliberately does not execute scripts.
 */
public final class ModCatalog {
    private static final int MAX_MODS = 128;
    private static final long MAX_MANIFEST_BYTES = 16 * 1024;
    private static final int SUPPORTED_API = 1;

    private ModCatalog() {}

    public static final class ModInfo {
        public final String id;
        public final String name;
        public final String version;
        public final String entry;
        public final int api;
        public final boolean enabled;
        public final File directory;
        public final String error;

        private ModInfo(String id, String name, String version, String entry, int api,
                        boolean enabled, File directory, String error) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.entry = entry;
            this.api = api;
            this.enabled = enabled;
            this.directory = directory;
            this.error = error;
        }

        public boolean isValid() { return error == null; }
    }

    /** Scans the supplied app-private mods/scripts directory. */
    public static List<ModInfo> scan(File scriptsDirectory) throws IOException {
        if (scriptsDirectory == null) throw new IllegalArgumentException("scriptsDirectory == null");
        if (!scriptsDirectory.exists() && !scriptsDirectory.mkdirs()) {
            throw new IOException("Cannot create scripts directory");
        }
        if (!scriptsDirectory.isDirectory()) throw new IOException("Scripts path is not a directory");

        File canonicalRoot = scriptsDirectory.getCanonicalFile();
        File[] children = canonicalRoot.listFiles();
        if (children == null) throw new IOException("Cannot list scripts directory");

        List<File> packages = new ArrayList<>();
        for (File child : children) {
            if (child.isDirectory() && !child.isHidden()) packages.add(child);
        }
        Collections.sort(packages, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });

        List<ModInfo> result = new ArrayList<>();
        for (File directory : packages) {
            if (result.size() >= MAX_MODS) break;
            result.add(readPackage(canonicalRoot, directory));
        }
        return Collections.unmodifiableList(result);
    }

    /** Enables or disables a previously discovered, valid package using a marker file. */
    public static void setEnabled(ModInfo mod, boolean enabled) throws IOException {
        if (mod == null || !mod.isValid()) throw new IllegalArgumentException("Invalid mod package");
        File directory = mod.directory.getCanonicalFile();
        File manifest = new File(directory, "mod.properties").getCanonicalFile();
        File script = new File(directory, mod.entry).getCanonicalFile();
        if (!directory.isDirectory() || !isInside(directory, manifest) || !manifest.isFile()
                || !isInside(directory, script) || !script.isFile()) {
            throw new IOException("Mod package changed since it was scanned");
        }

        File marker = new File(directory, ".enabled").getCanonicalFile();
        if (!isInside(directory, marker)) throw new IOException("Enable marker escapes package");
        if (enabled) {
            if (marker.exists() && !marker.isFile()) throw new IOException("Enable marker is not a file");
            if (!marker.exists() && !marker.createNewFile()) throw new IOException("Cannot enable mod");
        } else if (marker.exists() && !marker.delete()) {
            throw new IOException("Cannot disable mod");
        }
    }

    private static ModInfo readPackage(File root, File directory) {
        String fallbackId = directory.getName();
        try {
            File canonicalDir = directory.getCanonicalFile();
            if (!isInside(root, canonicalDir) || !canonicalDir.isDirectory()) {
                return invalid(fallbackId, directory, "Package directory escapes scripts root");
            }

            File manifest = new File(canonicalDir, "mod.properties").getCanonicalFile();
            if (!isInside(canonicalDir, manifest) || !manifest.isFile()) {
                return invalid(fallbackId, canonicalDir, "Missing mod.properties");
            }
            if (manifest.length() <= 0 || manifest.length() > MAX_MANIFEST_BYTES) {
                return invalid(fallbackId, canonicalDir, "Manifest size is invalid");
            }

            Properties properties = new Properties();
            try (BufferedInputStream input = new BufferedInputStream(new FileInputStream(manifest))) {
                properties.load(input);
            }

            String id = clean(properties.getProperty("id"));
            String name = clean(properties.getProperty("name"));
            String version = clean(properties.getProperty("version"));
            String entry = clean(properties.getProperty("entry"));
            String apiText = clean(properties.getProperty("api"));

            if (!validId(id)) return invalid(fallbackId, canonicalDir, "Invalid mod id");
            if (name == null || name.length() > 80) return invalid(id, canonicalDir, "Invalid mod name");
            if (version == null || version.length() > 32) return invalid(id, canonicalDir, "Invalid version");
            if (!validEntry(entry)) return invalid(id, canonicalDir, "Entry must be a relative .lua file");
            if (!"1".equals(apiText)) return invalid(id, canonicalDir, "Unsupported script API");

            File script = new File(canonicalDir, entry).getCanonicalFile();
            if (!isInside(canonicalDir, script) || !script.isFile()) {
                return invalid(id, canonicalDir, "Script entry is missing or outside package");
            }
            boolean enabled = new File(canonicalDir, ".enabled").isFile();
            return new ModInfo(id, name, version, entry, SUPPORTED_API, enabled, canonicalDir, null);
        } catch (Exception exception) {
            return invalid(fallbackId, directory, "Cannot read package: " + exception.getClass().getSimpleName());
        }
    }

    private static ModInfo invalid(String id, File directory, String error) {
        return new ModInfo(id, null, null, null, 0, false, directory, error);
    }

    private static String clean(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.length() == 0 ? null : trimmed;
    }

    private static boolean validId(String id) {
        if (id == null || id.length() > 48) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!(c >= 'a' && c <= 'z') && !(c >= '0' && c <= '9') && c != '-' && c != '_') return false;
        }
        return true;
    }

    private static boolean validEntry(String entry) {
        if (entry == null || entry.length() > 128 || entry.startsWith("/") || entry.indexOf('\\') >= 0) return false;
        if (!entry.endsWith(".lua")) return false;
        String[] parts = entry.split("/");
        for (String part : parts) {
            if (part.length() == 0 || ".".equals(part) || "..".equals(part)) return false;
        }
        return true;
    }

    private static boolean isInside(File parent, File child) throws IOException {
        String prefix = parent.getCanonicalPath() + File.separator;
        return child.getCanonicalPath().startsWith(prefix);
    }
}
