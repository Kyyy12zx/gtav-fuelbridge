# Android Script Loader Design

## Goal

Provide an Android-native mod loading system for the GTA V ARM64 APK so users can add and enable compatible HUD/gameplay scripts without rebuilding the APK for every script.

## Compatibility boundary

- Windows GTA V `.dll` plugins and ScriptHookVDotNet assemblies are not directly loadable by this Android APK.
- Android uses ARM64 ELF shared libraries (`.so`), not Windows PE DLLs.
- The first supported script format should be sandboxed Lua (`.lua`) interpreted inside the Android process.
- Native `.so` plugins may be considered later, only with a stable ABI and explicit safety checks.

## Proposed layout

```
Android/data/com.thegwchr.fuzzy/files/mods/
  scripts/
    example-hud/
      mod.properties
      main.lua
```

Example manifest:

```properties
id=example-hud
name=Example HUD
version=1.0.0
entry=main.lua
api=1
```

Stage 1 catalog implementation: `ModCatalog.java` discovers packages, validates manifest and entry paths, limits scanning to 128 packages, and reports whether a `.enabled` marker exists. It does not execute Lua or call GTA natives.

## Runtime architecture

1. Java/Kotlin mod manager scans the app-owned mods directory and lists valid manifests.
2. Java-side LuaJ runtime creates an isolated Globals environment per enabled script, with only selected base/table/string/math libraries.
3. A narrow host API will expose only verified game functions to scripts; the current runtime exposes metadata and logging only.
4. Script callbacks such as `onInit`, `onTick`, and `onDraw` are dispatched only from a verified safe game-thread/tick integration point.
5. A fault in one script is caught and logged; it must not terminate the game or prevent other scripts from loading.

## Initial API contract

The initial API should be deliberately small:
- logging and script metadata;
- enable/disable and reload controls;
- lifecycle callbacks;
- HUD drawing primitives only after a verified rendering hook exists.

Vehicle/player telemetry and game-native calls must not be exposed until their signatures, thread requirements, and return semantics are verified against this APK.

## Staged implementation

- Stage 1: define manifest format, directory discovery, validation, and mod-manager status UI.
- Stage 2: integrate pinned LuaJ 3.0.1 and remove file, OS, package, Java-reflection, and debug entry points from script globals. A Gradle compile workflow validates the Java core.
- Stage 3: prove a safe callback/tick path in the target APK.
- Stage 4: expose verified HUD drawing APIs and ship a sample HUD script.
- Stage 5: add verified gameplay APIs, then evaluate optional native plugin support.

## Current blockers

- The target APK's Java/native bridge has not yet yielded a proven safe script callback or game-thread dispatch point.
- The existing SHV bridge does not yet provide verified player-vehicle speed and engine-running telemetry.
- No APK rebuild/signing toolchain has yet been run against the user's APK.

## Runtime implementation status

`LuaModRuntime.java` now loads enabled `.lua` package entries using LuaJ 3.0.1 with a reduced global environment. It supports `onInit`, `onTick`, and `onDraw` callback lookup and routes `print()` to the host logger. It does not expose GTA natives or Android/Java APIs. This is not yet production-safe for untrusted scripts: Lua instruction quotas are not implemented, so a non-terminating script can consume CPU. Do not wire callbacks to the game until an execution budget and a verified game-thread/render hook exist.

Until those blockers are resolved, the runtime is a compile-validated core component, not an installed APK feature.


## Catalog-to-runtime integration

`ModManager.java` now coordinates catalog discovery, enabled-package loading, duplicate-ID rejection, isolated load errors, and lifecycle callback dispatch. `LuaModRuntimeTest.java` covers enabled/disabled packages, restricted globals, logging, and callback invocation. The test workflow runs Gradle `build`, which includes unit tests.

Important: `tick()` and `draw()` are host entry points only. They are not connected to GTA or Android render/game threads. Do not call them from arbitrary threads. The LuaJ runtime currently has a script-size cap but no instruction/time budget; untrusted scripts must not be enabled in a public mod ecosystem until execution quotas and stronger isolation are implemented.


## Front-end placement requested

The in-game front-end should add a dedicated `MODS` tab immediately to the right of `SANDBOX`, matching the existing top navigation style:

`ONLINE | STORY | SANDBOX | MODS`

The Mods page should list detected packages with name, version, enabled/disabled state, and validation error where applicable. Selecting a package should show its details and an enable/disable control. The page must not replace or overlay the existing HUD, and Story mode's existing "mods disabled" protection must remain respected until a supported mod-enabled mode is explicitly available.

`ModMenuModel.java` provides the catalog refresh and enable/disable data operations for that future page. It does not draw the tab or alter the GTA front-end. The APK repository does not contain the original front-end activity/layout source, so the visual tab cannot yet be installed into the game.
