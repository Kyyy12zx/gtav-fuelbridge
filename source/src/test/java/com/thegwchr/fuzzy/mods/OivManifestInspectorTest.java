package com.thegwchr.fuzzy.mods;

import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.junit.Assert.*;

public class OivManifestInspectorTest {
    @Test public void summarizesOivOperationsWithoutApplyingThem() throws Exception {
        String xml = "<package><metadata><name>Example Vehicle</name></metadata>"
                + "<content><archive path='update.rpf'><add source='a'/><replace source='b'/>"
                + "<delete source='c'/></archive></content></package>";
        File oiv = oiv(xml);
        try {
            OivManifestInspector.Summary summary = OivManifestInspector.inspect(oiv);
            assertEquals("Example Vehicle", summary.packageName);
            assertEquals(1, summary.addOperations);
            assertEquals(1, summary.replaceOperations);
            assertEquals(1, summary.deleteOperations);
            assertTrue(summary.hasArchiveOperations);
            assertEquals(1, summary.payloadFiles);
            assertEquals(4L, summary.declaredPayloadBytes);
        } finally { oiv.delete(); }
    }

    @Test public void rejectsDoctypeAndExternalEntityManifest() throws Exception {
        String xml = "<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]>"
                + "<package><metadata><name>&e;</name></metadata></package>";
        File oiv = oiv(xml);
        try {
            try {
                OivManifestInspector.inspect(oiv);
                fail("DOCTYPE must be rejected");
            } catch (java.io.IOException expected) { }
        } finally { oiv.delete(); }
    }

    @Test public void acceptsSafeDirectoryEntries() throws Exception {
        File file = Files.createTempFile("directory", ".oiv").toFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            out.putNextEntry(new ZipEntry("content/"));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("assembly.xml"));
            out.write("<package/>".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        try { assertNotNull(OivManifestInspector.inspect(file)); }
        finally { file.delete(); }
    }

    @Test public void rejectsDirectoryPathDuplicateWithTrailingSlashDifference() throws Exception {
        File file = Files.createTempFile("duplicate-dir", ".oiv").toFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            out.putNextEntry(new ZipEntry("assembly.xml"));
            out.write("<package/>".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("content/"));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("content"));
            out.write(1);
            out.closeEntry();
        }
        try {
            OivManifestInspector.inspect(file);
            fail("Directory and file aliases must be rejected");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("duplicate"));
        } finally { file.delete(); }
    }

    @Test public void rejectsTraversalInOivPayloadPaths() throws Exception {
        File file = Files.createTempFile("unsafe", ".oiv").toFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            out.putNextEntry(new ZipEntry("assembly.xml"));
            out.write("<package/>".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("../outside.dat"));
            out.write(1);
            out.closeEntry();
        }
        try {
            OivManifestInspector.inspect(file);
            fail("Unsafe OIV path must be rejected");
        } catch (java.io.IOException expected) { }
        finally { file.delete(); }
    }

    private static File oiv(String xml) throws Exception {
        File file = Files.createTempFile("test", ".oiv").toFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            out.putNextEntry(new ZipEntry("assembly.xml"));
            out.write(xml.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("content/example.dat"));
            out.write(new byte[] {1, 2, 3, 4});
            out.closeEntry();
        }
        return file;
    }
}
