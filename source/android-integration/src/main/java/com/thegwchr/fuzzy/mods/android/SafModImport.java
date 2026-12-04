package com.thegwchr.fuzzy.mods.android;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import com.thegwchr.fuzzy.mods.ModImportCoordinator;
import com.thegwchr.fuzzy.mods.ModInstaller;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * Android Storage Access Framework adapter.
 *
 * Call from an Activity/Fragment after ACTION_OPEN_DOCUMENT returns a Uri.
 * This source belongs in the Android host module; it is intentionally outside
 * the pure-Java core source set because it imports Android framework classes.
 */
public final class SafModImport {
    private SafModImport() {}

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
