package com.thegwchr.fuzzy.mods;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class ModPackageInspectorTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void detectsAddOnDlcWithoutClaimingItIsInstalled() throws Exception {
        File archive = zip("addon.zip", "dlcpacks/example/dlc.rpf");
        ModPackageInspector.Inspection result = ModPackageInspector.inspect(archive);
        assertEquals(ModPackageInspector.Type.ADD_ON_DLC, result.type);
        assertTrue(result.hasDlcRpf);
        assertFalse(result.message.toLowerCase().contains("installed"));
    }

    @Test public void exposesDlcPathAndPackName() throws Exception {
        File archive = zip("named-addon.zip", "dlcpacks/sultan/dlc.rpf");
        ModPackageInspector.Inspection result = ModPackageInspector.inspect(archive);
        assertEquals(1, result.dlcRpfCount);
        assertEquals("dlcpacks/sultan/dlc.rpf", result.dlcRpfPath);
        assertEquals("sultan", result.suggestedPackName);
    }

    @Test public void rejectsAmbiguousMultipleDlcArchives() throws Exception {
        File archive = zip("ambiguous.zip", "one/dlc.rpf", "two/dlc.rpf");
        ModPackageInspector.Inspection result = ModPackageInspector.inspect(archive);
        assertEquals(ModPackageInspector.Type.UNKNOWN, result.type);
        assertEquals(2, result.dlcRpfCount);
        assertFalse(result.hasDlcRpf);
        assertNull(result.suggestedPackName);
    }

    @Test public void rejectsDlcRpfOutsideExpectedPackLayout() throws Exception {
        File archive = zip("bad-layout.zip", "somewhere/dlc.rpf");
        ModPackageInspector.Inspection result = ModPackageInspector.inspect(archive);
        assertEquals(ModPackageInspector.Type.UNKNOWN, result.type);
        assertNull(result.suggestedPackName);
    }

    @Test public void rejectsCaseInsensitiveDuplicateEntries() throws Exception {
        File archive = zip("duplicate.zip", "dlcpacks/test/dlc.rpf", "DLCPACKS/TEST/DLC.RPF");
        try {
            ModPackageInspector.inspect(archive);
            fail("Expected duplicate path rejection");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("Duplicate"));
        }
    }

    @Test public void detectsLooseAssetsAndPcPaths() throws Exception {
        File archive = zip("vehicle.zip", "x64/vehicles/example.yft",
                "x64/vehicles/example.ytd", "data/vehicles.meta");
        ModPackageInspector.Inspection result = ModPackageInspector.inspect(archive);
        assertEquals(ModPackageInspector.Type.LOOSE_ASSETS, result.type);
        assertEquals(3, result.supportedAssets);
        assertTrue(result.hasPcX64Paths);
    }

    @Test public void reportsYdrAsUnsupportedWhenItIsTheOnlyRecognizedAsset() throws Exception {
        File archive = zip("weapon.zip", "weapons/example.ydr");
        assertEquals(ModPackageInspector.Type.UNSUPPORTED_ASSETS,
                ModPackageInspector.inspect(archive).type);
    }

    @Test public void rejectsUnsafeArchivePaths() throws Exception {
        File archive = zip("unsafe.zip", "../outside.yft");
        try {
            ModPackageInspector.inspect(archive);
            fail("Expected unsafe path rejection");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("Unsafe"));
        }
    }

    private File zip(String name, String... paths) throws Exception {
        File file = new File(temporary.getRoot(), name);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            for (String path : paths) {
                out.putNextEntry(new ZipEntry(path));
                out.write(1);
                out.closeEntry();
            }
        }
        return file;
    }
}
