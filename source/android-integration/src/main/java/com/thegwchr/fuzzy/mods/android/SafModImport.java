package com.thegwchr.fuzzy.mods.android;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import com.thegwchr.fuzzy.mods.ModImportCoordinator;
import com.thegwchr.fuzzy.mods.ModInstaller;
import com.thegwchr.fuzzy.mods.ModInputFormat;
import com.thegwchr.fuzzy.mods.ModPackageInspector;
import com.thegwchr.fuzzy.mods.OivManifestInspector;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Android Storage Access Framework adapter for selecting mod files. */
public final class SafModImport {
    private static final long MAX_INSPECTION_BYTES = 128L * 1024L * 1024L;

    public static final class SelectedModInfo {
        public final String displayName;
        public final ModInputFormat.Type format;
        public final ModPackageInspector.Inspection zip;
        public final OivManifestInspector.Summary oiv;

        private SelectedModInfo(String name, ModInputFormat.Type format,
                ModPackageInspector.Inspection zip, OivManifestInspector.Summary oiv) {
            this.displayName = name;
            this.format = format;
            this.zip = zip;
            this.oiv = oiv;
        }
    }

    private SafModImport() {}

    /** Stages a picked file privately and performs read-only format/package inspection. */
    public static SelectedModInfo inspectSelected(ContentResolver resolver, Uri uri,
            File cacheDir) throws IOException {
        String displayName = queryDisplayName(resolver, uri);
        String suffix = safeSuffix(displayName);
        if (cacheDir == null) throw new IOException("Private cache directory is missing");
        if (!cacheDir.exists() && !cacheDir.mkdirs()) throw new IOException("Cannot create private cache");
        File staged = File.createTempFile("mod-inspect-", suffix, cacheDir);
        try {
            InputStream selected = resolver.openInputStream(uri);
            if (selected == null) throw new IOException("Android could not open selected document");
            long total = 0;
            try (InputStream input = new BufferedInputStream(selected);
                 BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(staged))) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_INSPECTION_BYTES) throw new IOException("Selected file exceeds inspection limit");
                    output.write(buffer, 0, read);
                }
            }
            ModInputFormat.Type format = ModInputFormat.detect(staged);
            ModPackageInspector.Inspection zip = null;
            OivManifestInspector.Summary oiv = null;
            if (format == ModInputFormat.Type.ZIP) zip = ModPackageInspector.inspect(staged);
            if (format == ModInputFormat.Type.OIV) oiv = OivManifestInspector.inspect(staged);
            return new SelectedModInfo(displayName, format, zip, oiv);
        } finally {
            if (staged.exists() && !staged.delete()) staged.deleteOnExit();
        }
    }

    private static String safeSuffix(String displayName) throws IOException {
        if (displayName == null || displayName.trim().length() == 0
                || displayName.indexOf('/') >= 0 || displayName.indexOf('\\') >= 0) {
            throw new IOException("Invalid selected filename");
        }
        int dot = displayName.lastIndexOf('.');
        if (dot < 0 || displayName.length() - dot > 12) return ".bin";
        return displayName.substring(dot).toLowerCase(java.util.Locale.ROOT);
    }

    public static ModInstaller.InstalledMod importZip(ContentResolver resolver, Uri uri,
            File cacheDir, File modsRoot, String id, String name) throws IOException {
        String displayName = queryDisplayName(resolver, uri);
        InputStream input = resolver.openInputStream(uri);
        if (input == null) throw new IOException("Android could not open the selected document");
        return ModImportCoordinator.importZip(input, displayName, cacheDir, modsRoot, id, name);
    }

    public static File importLooseFile(ContentResolver resolver, Uri uri,
            File cacheDir, File destination) throws IOException {
        String displayName = queryDisplayName(resolver, uri);
        InputStream input = resolver.openInputStream(uri);
        if (input == null) throw new IOException("Android could not open the selected document");
        return ModImportCoordinator.importLooseFile(input, displayName, cacheDir, destination);
    }

    private static String queryDisplayName(ContentResolver resolver, Uri uri) throws IOException {
        if (resolver == null || uri == null) throw new IOException("Selected document is missing");
        try (Cursor cursor = resolver.query(uri, new String[] { OpenableColumns.DISPLAY_NAME },
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String name = cursor.getString(index);
                    if (name != null && name.trim().length() > 0) return name;
                }
            }
        } catch (RuntimeException error) {
            throw new IOException("Cannot read selected document name", error);
        }
        throw new IOException("Selected document has no display name");
    }
}
