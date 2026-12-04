package com.thegwchr.fuzzy.mods;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.compiler.LuaC;
import org.luaj.vm2.lib.BaseLib;
import org.luaj.vm2.lib.MathLib;
import org.luaj.vm2.lib.StringLib;
import org.luaj.vm2.lib.TableLib;
import org.luaj.vm2.lib.VarArgFunction;
import org.luaj.vm2.LoadState;

/**
 * Restricted LuaJ runtime for one Android mod.
 *
 * This is a first runtime layer only: it intentionally exposes no GTA natives,
 * Android APIs, Java reflection, filesystem, networking, OS, or package loader.
 * Do not execute untrusted scripts in production until an instruction budget
 * and a verified game-thread dispatch mechanism are implemented.
 */
public final class LuaModRuntime {
    public interface Logger {
        void log(String modId, String message);
    }

    private static final int MAX_SCRIPT_BYTES = 256 * 1024;
    private final Logger logger;

    public LuaModRuntime(Logger logger) {
        if (logger == null) throw new IllegalArgumentException("logger == null");
        this.logger = logger;
    }

    /** Loads one enabled catalog entry and runs its top-level chunk. */
    public LuaScriptInstance load(ModCatalog.ModInfo mod) throws IOException {
        if (mod == null || !mod.isValid() || !mod.enabled) {
            throw new IllegalArgumentException("Mod is invalid or disabled");
        }

        File packageDir = mod.directory.getCanonicalFile();
        File script = new File(packageDir, mod.entry).getCanonicalFile();
        String prefix = packageDir.getCanonicalPath() + File.separator;
        if (!script.getPath().startsWith(prefix) || !script.isFile()) {
            throw new IOException("Script path is outside its package or missing");
        }
        long length = script.length();
        if (length <= 0 || length > MAX_SCRIPT_BYTES) {
            throw new IOException("Script size is invalid");
        }

        byte[] bytes;
        try (FileInputStream input = new FileInputStream(script);
             ByteArrayOutputStream output = new ByteArrayOutputStream((int) length)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_SCRIPT_BYTES) {
                    throw new IOException("Script is too large");
                }
                output.write(buffer, 0, count);
            }
            bytes = output.toByteArray();
        }
        String source = new String(bytes, StandardCharsets.UTF_8);

        Globals globals = createRestrictedGlobals(mod.id);
        try {
            globals.load(new StringReader(source), mod.entry).call();
        } catch (RuntimeException error) {
            throw new IOException("Lua load failed for " + mod.id + ": " + error.getMessage(), error);
        }
        return new LuaScriptInstance(mod.id, globals);
    }

    private Globals createRestrictedGlobals(final String modId) {
        final Globals globals = new Globals();
        globals.load(new BaseLib());
        // BaseLib creates a placeholder package table without package.loaded.
        // TableLib treats any non-nil package as fully initialized and indexes
        // package.loaded, so remove the unsupported package namespace first.
        globals.set("package", LuaValue.NIL);
        globals.load(new TableLib());
        globals.load(new StringLib());
        globals.load(new MathLib());
        LoadState.install(globals);
        LuaC.install(globals);

        // Remove dynamic loading and standard-library entry points that could
        // access files, OS services, packages, Java, or debug internals.
        globals.set("dofile", LuaValue.NIL);
        globals.set("loadfile", LuaValue.NIL);
        globals.set("load", LuaValue.NIL);
        globals.set("loadstring", LuaValue.NIL);
        globals.set("require", LuaValue.NIL);
        globals.set("package", LuaValue.NIL);
        globals.set("io", LuaValue.NIL);
        globals.set("os", LuaValue.NIL);
        globals.set("luajava", LuaValue.NIL);
        globals.set("debug", LuaValue.NIL);
        globals.set("collectgarbage", LuaValue.NIL);
        globals.set("print", new VarArgFunction() {
            @Override public Varargs invoke(Varargs args) {
                StringBuilder line = new StringBuilder();
                for (int i = 1; i <= args.narg(); i++) {
                    if (i > 1) line.append('\t');
                    line.append(args.arg(i).tojstring());
                }
                logger.log(modId, line.toString());
                return LuaValue.NONE;
            }
        });
        globals.set("MOD_ID", LuaValue.valueOf(modId));
        globals.set("MOD_API", LuaValue.valueOf(1));
        return globals;
    }

    public static final class LuaScriptInstance {
        private final String modId;
        private final Globals globals;
        private boolean stopped;

        private LuaScriptInstance(String modId, Globals globals) {
            this.modId = modId;
            this.globals = globals;
        }

        public synchronized void callInit() { call("onInit"); }
        public synchronized void callTick() { call("onTick"); }
        public synchronized void callDraw() { call("onDraw"); }

        public synchronized void stop() {
            stopped = true;
        }

        private void call(String callback) {
            if (stopped) return;
            LuaValue function = globals.get(callback);
            if (function.isnil()) return;
            if (!function.isfunction()) {
                throw new IllegalStateException(modId + "." + callback + " must be a function");
            }
            try {
                function.call();
            } catch (RuntimeException error) {
                stopped = true;
                throw new IllegalStateException("Mod " + modId + " stopped after " + callback
                        + " failed: " + error.getMessage(), error);
            }
        }
    }
}
