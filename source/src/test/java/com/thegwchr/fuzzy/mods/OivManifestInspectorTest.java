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

    private static File oiv(String xml) throws Exception {
        File file = Files.createTempFile("test", ".oiv").toFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            out.putNextEntry(new ZipEntry("assembly.xml"));
            out.write(xml.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        return file;
    }
}
