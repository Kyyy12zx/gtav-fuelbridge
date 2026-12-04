package com.thegwchr.fuzzy.mods;

import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.junit.Assert.assertEquals;

public class ModInputFormatTest {
    @Test public void detectsAsiAndAndroidNativeLibraries() throws Exception {
        File asi = Files.createTempFile("mod", ".asi").toFile();
        File so = Files.createTempFile("mod", ".so").toFile();
        try {
            assertEquals(ModInputFormat.Type.ASI, ModInputFormat.detect(asi));
            assertEquals(ModInputFormat.Type.ANDROID_NATIVE_SO, ModInputFormat.detect(so));
        } finally { asi.delete(); so.delete(); }
    }

    @Test public void detectsRar4AndRar5Signatures() throws Exception {
        assertRar(".rar", new byte[] {0x52,0x61,0x72,0x21,0x1a,0x07,0x00}, ModInputFormat.Type.RAR4);
        assertRar(".rar", new byte[] {0x52,0x61,0x72,0x21,0x1a,0x07,0x01,0x00}, ModInputFormat.Type.RAR5);
    }

    @Test public void distinguishesOivFromOrdinaryZip() throws Exception {
        File oiv = zip(".oiv", "assembly.xml");
        File zip = zip(".zip", "mod/readme.txt");
        try {
            assertEquals(ModInputFormat.Type.OIV, ModInputFormat.detect(oiv));
            assertEquals(ModInputFormat.Type.ZIP, ModInputFormat.detect(zip));
        } finally { oiv.delete(); zip.delete(); }
    }

    private static void assertRar(String suffix, byte[] signature, ModInputFormat.Type expected)
            throws Exception {
        File file = Files.createTempFile("rar", suffix).toFile();
        try (FileOutputStream out = new FileOutputStream(file)) { out.write(signature); }
        try { assertEquals(expected, ModInputFormat.detect(file)); } finally { file.delete(); }
    }

    private static File zip(String suffix, String entry) throws Exception {
        File file = Files.createTempFile("mod", suffix).toFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            out.putNextEntry(new ZipEntry(entry));
            out.write(1);
            out.closeEntry();
        }
        return file;
    }
}
