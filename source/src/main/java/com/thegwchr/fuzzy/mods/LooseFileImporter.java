package com.thegwchr.fuzzy.mods;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/** Imports one loose mod file as data; it never loads or executes the file. */
public final class LooseFileImporter {
    public static final long MAX_FILE_BYTES = 64L * 1024L * 1024L;
    private LooseFileImporter() {}

    public static File importFile(File source, File destinationDirectory) throws IOException {
        if (source == null || !source.isFile() || !source.canRead()) {
            throw new IOException("Source file is not readable");
        }
        long length = source.length();
        if (length <= 0 || length > MAX_FILE_BYTES) {
            throw new IOException("File is empty or exceeds the 64 MiB limit");
        }
        if (destinationDirectory == null) throw new IOException("Destination is missing");
        if (!destinationDirectory.exists() && !destinationDirectory.mkdirs()) {
            throw new IOException("Cannot create destination directory");
        }
        File root = destinationDirectory.getCanonicalFile();
        if (!root.isDirectory()) throw new IOException("Destination is not a directory");
        String name = source.getName();
        if (name.length() == 0 || name.equals(".") || name.equals("..")
                || name.indexOf('/') >= 0 || name.indexOf('\\\\') >= 0) {
            throw new IOException("Invalid source filename");
        }
        File target = new File(root, name).getCanonicalFile();
        if (!target.getParentFile().equals(root) || target.exists()) {
            throw new IOException("Destination file already exists or is unsafe");
        }
        File temporary = new File(root, "." + name + ".importing").getCanonicalFile();
        if (!temporary.getParentFile().equals(root) || temporary.exists()) {
            throw new IOException("Temporary destination already exists");
        }
        long copied = 0;
        try (BufferedInputStream input = new BufferedInputStream(new FileInputStream(source));
             BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(temporary))) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                copied += read;
                if (copied > MAX_FILE_BYTES) throw new IOException("File exceeds import limit");
                output.write(buffer, 0, read);
            }
        } catch (IOException failure) {
            temporary.delete();
            throw failure;
        }
        if (copied != length) {
            temporary.delete();
            throw new IOException("Source file changed during import");
        }
        if (!temporary.renameTo(target)) {
            temporary.delete();
            throw new IOException("Cannot finalize file import");
        }
        return target;
    }
}
