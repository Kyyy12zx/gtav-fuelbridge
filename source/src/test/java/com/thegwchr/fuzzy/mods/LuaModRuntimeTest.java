package com.thegwchr.fuzzy.mods;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class LuaModRuntimeTest {
    @Test public void loadsEnabledModAndRunsCallbacks() throws Exception {
        File root = Files.createTempDirectory("lua-mods").toFile();
        File modDir = new File(root, "sample");
        assertTrue(modDir.mkdir());
        write(new File(modDir, "mod.properties"),
                "id=sample\nname=Sample\nversion=1.0\nentry=main.lua\napi=1\n");
        write(new File(modDir, ".enabled"), "");
        write(new File(modDir, "main.lua"),
                "assert(io == nil and os == nil and require == nil and luajava == nil)\n"
                + "assert(package == nil and debug == nil and dofile == nil and loadfile == nil)\n"
                + "assert(load == nil and loadstring == nil and collectgarbage == nil)\n"
                + "function onInit() print('init:' .. MOD_ID) end\n"
                + "function onTick() print('tick') end\n"
                + "function onDraw() print('draw') end\n");

        List<String> logs = new ArrayList<String>();
        ModManager manager = new ModManager((id, message) -> logs.add(id + ":" + message));
        List<ModManager.LoadResult> results = manager.reload(root);

        assertEquals(1, results.size());
        if (!results.get(0).loaded) {
            System.out.println("LUA_LOAD_DIAGNOSTIC: " + results.get(0).error);
            fail("Mod load failed: " + results.get(0).error);
        }
        assertEquals(1, manager.loadedCount());
        manager.tick();
        manager.draw();

        assertTrue(logs.contains("sample:init:sample"));
        assertTrue(logs.contains("sample:tick"));
        assertTrue(logs.contains("sample:draw"));
        manager.stopAll();
        assertEquals(0, manager.loadedCount());
    }

    @Test public void disabledModIsNotLoaded() throws Exception {
        File root = Files.createTempDirectory("lua-disabled").toFile();
        File modDir = new File(root, "disabled");
        assertTrue(modDir.mkdir());
        write(new File(modDir, "mod.properties"),
                "id=disabled\nname=Disabled\nversion=1\nentry=main.lua\napi=1\n");
        write(new File(modDir, "main.lua"), "print('should-not-run')");

        ModManager manager = new ModManager((id, message) -> fail("disabled mod ran"));
        assertTrue(manager.reload(root).isEmpty());
        assertEquals(0, manager.loadedCount());
    }

    private static void write(File file, String value) throws Exception {
        Files.write(file.toPath(), value.getBytes(StandardCharsets.UTF_8));
    }
}
