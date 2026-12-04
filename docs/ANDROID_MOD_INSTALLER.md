# Android Mod Installer Core

This module is the first implementation slice for bringing a mod-import workflow to the existing GTA V Android APK. It is a library core only; it is not yet connected to the APK's Android UI or native game lifecycle.

## Current behavior

- Imports user-selected **ZIP** archives into a caller-provided app-private mods directory.\n- Imports one loose file (including `.asi` or `.so`) into a chosen app-private folder as inert data, with a 64 MiB limit and collision-safe finalization.
- Extracts into a temporary staging directory and renames only after successful extraction.
- Rejects absolute paths, traversal segments, backslashes, drive-style paths, duplicate entries, and duplicate mod IDs.
- Limits extraction to 2,048 entries, 64 MiB per file, and 128 MiB total uncompressed data.
- Lists installed packages and their enabled marker state.
- Supports enable, disable, and uninstall operations.
- Keeps imported packages separate from `mods/scripts`, so arbitrary archive contents are not treated as executable Lua packages.

## Not implemented yet

- Android document-picker / SAF UI and progress display. The pure-Java `ModImportCoordinator` now accepts the `InputStream` returned by `ContentResolver.openInputStream(uri)`, so an Android host can pass the selected document without adding Android dependencies to this core.
- RAR and OIV parsing. OIV is not assumed to be a plain ZIP; its manifest/install operations need separate validation.
- Direct ASI/native library loading. Importing an `.asi` or `.so` file is not proof it is compatible or loaded by the game.
- Automatic destination mapping for game assets. Each mod type needs an explicit, validated destination rule.
- Integration into the original APK menu and game callbacks.

Windows PC ASI plugins and ScriptHookVDotNet assemblies are not Android ARM64 plugins. The installer must not execute imported files. Native plugin support requires a separately verified Android ARM64 loader and game-safe load point.

## API

Use `ModInstaller.installZip(archive, appPrivateModsDirectory, id, name)`, then `list`, `setEnabled`, and `uninstall`. The Android host must obtain the source archive through the system document picker and provide an app-private destination directory.
