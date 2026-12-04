package com.thegwchr.fuzzy.mods;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.junit.Assert.*;

public class ModImportCoordinatorTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void importsZipFromSelectedDocumentStream() throws Exception {
        File archive = new File(temporary.getRoot(), "input.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry("mod/data.txt"));
            zip.write("ok".getBytes("UTF-8"));
            zip.closeEntry();
        }
        byte[] bytes = read(archive);
        File cache = temporary.newFolder("cache");
        File mods = temporary.newFolder("mods");
        ModInstaller.InstalledMod result = ModImportCoordinator.importZip(
                new ByteArrayInputStream(bytes), "picked.zip", cache, mods, "picked", "Picked");
        assertTrue(new File(result.directory, "mod/data.txt").isFile());
        assertEquals(0, cache.list().length);
    }

    @Test public void inspectsSelectedDlcZipWithoutInstallingIt() throws Exception {
        File archive = new File(temporary.getRoot(), "addon.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry("dlcpacks/sample/dlc.rpf"));
            zip.write(new byte[] {1, 2, 3});
            zip.closeEntry();
        }
        File cache = temporary.newFolder("inspect-cache");
        File mods = temporary.newFolder("mods");
        ModPackageInspector.Inspection result = ModImportCoordinator.inspectSelectedZip(
                new ByteArrayInputStream(read(archive)), "addon.zip", cache);

        assertEquals(ModPackageInspector.Type.ADD_ON_DLC, result.type);
        assertEquals(0, cache.list().length);
        assertEquals(0, mods.list().length);
    }

    @Test public void rejectsNonZipSelectedDocument() throws Exception {
        try {
            ModImportCoordinator.importZip(new ByteArrayInputStream(new byte[] {1}),
                    "payload.rar", temporary.getRoot(), temporary.newFolder("mods"), "x", "X");
            fail("Expected unsupported extension");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("ZIP"));
        }
    }

    @Test public void rejectsSpecialLooseFilenameAndClosesStream() throws Exception {
        final boolean[] closed = {false};
        ByteArrayInputStream stream = new ByteArrayInputStream(new byte[] {1}) {
            @Override public void close() throws java.io.IOException {
                closed[0] = true;
                super.close();
            }
        };
        try {
            ModImportCoordinator.importLooseFile(stream, "..",
                    temporary.getRoot(), temporary.newFolder("loose"));
            fail("Expected invalid filename");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("name"));
        }
        assertTrue("Rejected stream must be closed", closed[0]);
    }

    @Test public void rejectsControlCharacterInLooseFilename() throws Exception {
        try {
            ModImportCoordinator.importLooseFile(new ByteArrayInputStream(new byte[] {1}),
                    "bad\nname.asi", temporary.getRoot(), temporary.newFolder("loose-control"));
            fail("Expected invalid filename");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("name"));
        }
    }

    @Test public void rejectsUnsupportedLooseFileExtension() throws Exception {
        File cache = temporary.newFolder("unknown-cache");
        try {
            ModImportCoordinator.importLooseFile(new ByteArrayInputStream(new byte[] {1}),
                    "notes.txt", cache, temporary.newFolder("unknown-destination"));
            fail("Expected unsupported file type");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("Unsupported"));
        }
        assertEquals(0, cache.list().length);
    }

    private byte[] read(File file) throws Exception {
        java.io.FileInputStream input = new java.io.FileInputStream(file);
        try {
            byte[] bytes = new byte[(int) file.length()];
            assertEquals(bytes.length, input.read(bytes));
            return bytes;
        } finally { input.close(); }
    }
}
