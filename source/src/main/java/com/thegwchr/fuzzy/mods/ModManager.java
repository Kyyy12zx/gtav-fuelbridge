package com.thegwchr.fuzzy.mods;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Coordinates catalog discovery and isolated Lua script instances.
 * It is deliberately not connected to GTA callbacks or Android UI yet.
 */
public final class ModManager {
    public static final class LoadResult {
        public final String modId;
        public final boolean loaded;
        public final String error;

        private LoadResult(String modId, boolean loaded, String error) {
            this.modId = modId;
            this.loaded = loaded;
            this.error = error;
        }
    }

    private final LuaModRuntime runtime;
    private final List<LuaModRuntime.LuaScriptInstance> instances =
            new ArrayList<LuaModRuntime.LuaScriptInstance>();

    public ModManager(LuaModRuntime.Logger logger) {
        runtime = new LuaModRuntime(logger);
    }

    /** Stops old instances, then loads each enabled and valid package independently. */
    public synchronized List<LoadResult> reload(File scriptsDirectory) throws IOException {
        stopAll();
        List<ModCatalog.ModInfo> catalog = ModCatalog.scan(scriptsDirectory);
        List<LoadResult> results = new ArrayList<LoadResult>();
        Set<String> ids = new HashSet<String>();

        for (ModCatalog.ModInfo mod : catalog) {
            if (!mod.isValid() || !mod.enabled) continue;
            if (!ids.add(mod.id)) {
                results.add(new LoadResult(mod.id, false, "Duplicate mod id"));
                continue;
            }
            try {
                LuaModRuntime.LuaScriptInstance instance = runtime.load(mod);
                try {
                    instance.callInit();
                    instances.add(instance);
                    results.add(new LoadResult(mod.id, true, null));
                } catch (RuntimeException initError) {
                    instance.stop();
                    results.add(new LoadResult(mod.id, false, initError.getMessage()));
                }
            } catch (Exception error) {
                StringWriter diagnostic = new StringWriter();
                error.printStackTrace(new PrintWriter(diagnostic));
                results.add(new LoadResult(mod.id, false,
                        error.getMessage() + "\\n" + diagnostic.toString()));
            }
        }
        return Collections.unmodifiableList(results);
    }

    /** Invoke only from a host-controlled safe thread; no GTA hook is wired yet. */
    public synchronized void tick() {
        invokeCallbacks(false);
    }

    /** Invoke only from a verified render callback; no render hook is wired yet. */
    public synchronized void draw() {
        invokeCallbacks(true);
    }

    public synchronized void stopAll() {
        for (LuaModRuntime.LuaScriptInstance instance : instances) instance.stop();
        instances.clear();
    }

    public synchronized int loadedCount() {
        return instances.size();
    }

    private void invokeCallbacks(boolean draw) {
        for (LuaModRuntime.LuaScriptInstance instance : instances) {
            try {
                if (draw) instance.callDraw();
                else instance.callTick();
            } catch (RuntimeException ignored) {
                // LuaScriptInstance stops itself after a callback failure.
            }
        }
    }
}
