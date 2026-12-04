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

    private byte[] read(File file) throws Exception {
        java.io.FileInputStream input = new java.io.FileInputStream(file);
        try {
            byte[] bytes = new byte[(int) file.length()];
            assertEquals(bytes.length, input.read(bytes));
            return bytes;
        } finally { input.close(); }
    }
}
