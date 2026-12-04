# FiveStar Port APK Reference Analysis

## Source inspected

User-provided reference APK: `GTA V Five Star Port.apk`.

Static inspection found:
- DEX classes under package `site.fivestarport.app`.
- Mod-related components named `ModInstaller` and `ModStore`.
- Native ARM64 library `libfivestar.so`.
- Mod import UI text explicitly lists `.zip`, `.rar`, `.oiv`, `.asi`, and loose files.
- The app describes automatic destination detection, installation status, and a Mods settings page.
- Strings identify `openiv.asi` and a Script Hook V fork fix used by ASI mods.
- The app explicitly says C# ScriptHookVDotNet / `scripthookvdotnet` is unsupported.
- Install records use `.install-record.json` (and a partial-record suffix).

This is static APK evidence only. It does not prove every format works with every GTA V Android build or expose the complete runtime behavior.

## Behavior to reproduce in our own implementation

1. Import a downloaded mod archive or loose files.
2. Inspect the package and identify supported formats.
3. Resolve destination paths against a known GTA V file index rather than trusting archive paths.
4. Stage files, validate them, then commit the installation.
5. Record every installed file so uninstall/rollback can remove only files owned by that mod.
6. Show installed mods and their state in a Mods manager UI.
7. Keep unsupported formats disabled with a clear reason.

## Compatibility boundaries

| Format | Reference APK evidence | Our target status |
| --- | --- | --- |
| ZIP | Import is advertised | Not implemented |
| RAR | Import is advertised | Not implemented |
| OIV | Import is advertised | Not implemented; requires package XML/path handling |
| ASI | Import and Script Hook V fork are referenced | Not implemented; needs compatible ARM64 loader in target game |
| Loose files | Import is advertised | Not implemented |
| Windows DLL / ScriptHookVDotNet | Explicitly marked unsupported | Not supported on Android |

## Integration constraints

- Do not copy `libfivestar.so`, decompiled classes, or proprietary implementation into this project. Reimplement the observable workflow with original code.
- A file installer is not itself an ASI runtime. ASI loading requires a compatible Android ARM64 Script Hook implementation and a verified startup/load point.
- The target APK's original game activity/front-end source is not in this repository. A Mods screen cannot be connected to the game's existing menu until that integration point is available.
- Never overwrite original game files without a verified backup/restore path and a tested per-mod install record.
- Do not claim that a mod is active merely because its files were copied. Distinguish imported, installed, enabled, and loaded states.

## Next implementation sequence

1. Stabilize and test the existing Lua loader core.
2. Implement a safe archive inspection/import layer with path traversal protection and staged writes.
3. Add an install manifest and per-file ownership records for rollback.
4. Add ZIP first; add RAR/OIV only with appropriate parsers and verified path mappings.
5. Integrate a compatible ARM64 ASI loader only after the target APK's native startup path is verified.
6. Connect the manager UI to the real target APK only when its activity/front-end integration source is available.
