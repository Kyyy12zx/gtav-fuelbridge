package com.thegwchr.fuzzy.mods;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * Data model for the in-game Mods tab.
 *
 * Intended tab order in the GTA V front-end:
 * ONLINE | STORY | SANDBOX | MODS
 *
 * This model does not draw UI. The target APK currently has no available
 * front-end source/layout to attach the tab to.
 */
public final class ModMenuModel {
    public static final String TAB_LABEL = "MODS";
    public static final int TAB_INDEX_AFTER_SANDBOX = 3;

    private final File scriptsDirectory;
    private List<ModCatalog.ModInfo> mods;

    public ModMenuModel(File scriptsDirectory) {
        if (scriptsDirectory == null) throw new IllegalArgumentException("scriptsDirectory == null");
        this.scriptsDirectory = scriptsDirectory;
    }

    public synchronized List<ModCatalog.ModInfo> refresh() throws IOException {
        mods = ModCatalog.scan(scriptsDirectory);
        return mods;
    }

    public synchronized List<ModCatalog.ModInfo> getMods() throws IOException {
        if (mods == null) return refresh();
        return mods;
    }

    public synchronized List<ModCatalog.ModInfo> setEnabled(String modId, boolean enabled)
            throws IOException {
        if (modId == null || modId.length() == 0) {
            throw new IllegalArgumentException("modId is empty");
        }
        if (mods == null) refresh();
        ModCatalog.ModInfo selected = null;
        for (ModCatalog.ModInfo mod : mods) {
            if (modId.equals(mod.id)) {
                selected = mod;
                break;
            }
        }
        if (selected == null) throw new IllegalArgumentException("Mod not found: " + modId);
        ModCatalog.setEnabled(selected, enabled);
        mods = ModCatalog.scan(scriptsDirectory);
        return mods;
    }
}
