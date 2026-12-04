package com.thegwchr.fuzzy.mods;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class ModInstallerTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void installsListsTogglesAndUninstallsZip() throws Exception {
        File archive = zip("sample.zip", "scripts/readme.txt", "hello");
        File root = temporary.newFolder("mods");

        ModInstaller.InstalledMod installed =
                ModInstaller.installZip(archive, root, "sample-mod", "Sample Mod");
        assertEquals(1, installed.files);
        assertFalse(installed.enabled);
        assertTrue(new File(installed.directory, "scripts/readme.txt").isFile());

        List<ModInstaller.InstalledMod> listed = ModInstaller.list(root);
        assertEquals(1, listed.size());
        assertFalse(listed.get(0).enabled);

        ModInstaller.setEnabled(root, "sample-mod", true);
        assertTrue(ModInstaller.list(root).get(0).enabled);
        ModInstaller.setEnabled(root, "sample-mod", false);
        assertFalse(ModInstaller.list(root).get(0).enabled);

        ModInstaller.uninstall(root, "sample-mod");
        assertTrue(ModInstaller.list(root).isEmpty());
    }

    @Test public void rejectsZipSlipAndCleansStagingDirectory() throws Exception {
        File archive = zip("unsafe.zip", "../outside.txt", "bad");
        File root = temporary.newFolder("mods");

        try {
            ModInstaller.installZip(archive, root, "unsafe-mod", "Unsafe Mod");
            fail("Expected unsafe archive path to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Unsafe"));
        }

        assertFalse(new File(temporary.getRoot(), "outside.txt").exists());
        assertFalse(new File(root, ".unsafe-mod.installing").exists());
    }

    @Test public void rejectsDuplicateInstallId() throws Exception {
        File archive = zip("first.zip", "data.txt", "one");
        File root = temporary.newFolder("mods");
        ModInstaller.installZip(archive, root, "duplicate", "First");
        try {
            ModInstaller.installZip(archive, root, "duplicate", "Second");
            fail("Expected duplicate ID to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("already exists"));
        }
    }

    @Test public void rejectsCaseInsensitiveDuplicatePaths() throws Exception {
        File archive = new File(temporary.getRoot(), "dupes.zip");
        try (ZipOutputStream output = new ZipOutputStream(new FileOutputStream(archive))) {
            output.putNextEntry(new ZipEntry("Data/file.txt"));
            output.write(1);
            output.closeEntry();
            output.putNextEntry(new ZipEntry("data/FILE.TXT"));
            output.write(2);
            output.closeEntry();
        }
        File root = temporary.newFolder("duplicate-path-mods");
        try {
            ModInstaller.installZip(archive, root, "dupe-path", "Duplicate Path");
            fail("Expected case-insensitive duplicate path rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Duplicate"));
        }
        assertFalse(new File(root, ".dupe-path.installing").exists());
    }

    @Test public void rejectsManagementWhenMetadataIdDoesNotMatchDirectory() throws Exception {
        File archive = zip("tampered.zip", "data.txt", "safe");
        File root = temporary.newFolder("tampered-mods");
        ModInstaller.InstalledMod installed =
                ModInstaller.installZip(archive, root, "trusted-mod", "Trusted Mod");

        try (FileOutputStream output = new FileOutputStream(
                new File(installed.directory, "install.properties"))) {
            output.write("id=other-mod\\nname=Trusted Mod\\nfiles=1\\n".getBytes("UTF-8"));
        }

        try {
            ModInstaller.setEnabled(root, "trusted-mod", true);
            fail("Expected mismatched metadata to be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("metadata"));
        }
        try {
            ModInstaller.uninstall(root, "trusted-mod");
            fail("Expected mismatched metadata to block uninstall");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("metadata"));
        }
        assertTrue(installed.directory.exists());
    }

    private File zip(String name, String entry, String value) throws IOException {
        File archive = new File(temporary.getRoot(), name);
        try (ZipOutputStream output = new ZipOutputStream(new FileOutputStream(archive))) {
            output.putNextEntry(new ZipEntry(entry));
            output.write(value.getBytes("UTF-8"));
            output.closeEntry();
        }
        return archive;
    }
}
