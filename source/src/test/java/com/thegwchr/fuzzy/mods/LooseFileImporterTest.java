package com.thegwchr.fuzzy.mods;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

public class LooseFileImporterTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void importsAsDataWithoutChangingFilename() throws Exception {
        File source = new File(temporary.getRoot(), "sample.asi");
        try (FileOutputStream out = new FileOutputStream(source)) { out.write(new byte[] {1, 2, 3}); }
        File destination = temporary.newFolder("mods");
        File imported = LooseFileImporter.importFile(source, destination);
        assertEquals("sample.asi", imported.getName());
        assertArrayEquals(new byte[] {1, 2, 3}, read(imported));
    }

    @Test public void rejectsDuplicateDestination() throws Exception {
        File source = new File(temporary.getRoot(), "sample.so");
        try (FileOutputStream out = new FileOutputStream(source)) { out.write(1); }
        File destination = temporary.newFolder("mods");
        LooseFileImporter.importFile(source, destination);
        try {
            LooseFileImporter.importFile(source, destination);
            fail("Expected duplicate to be rejected");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("already exists"));
        }
    }

    private byte[] read(File file) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(file);
        try { byte[] data = new byte[(int) file.length()]; assertEquals(data.length, in.read(data)); return data; }
        finally { in.close(); }
    }
}
