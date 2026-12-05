# Target APK integration audit

Audit target: `GTA_V_NS_TRAINER_V2.3_POSTING.apk` (reassembled from the four uploaded parts).

## Verified archive facts

- SHA-256: `f60b4fa8217d688b36096b9ed9847b0a5d5670c1993b7c88827f43622a6bcb24`
- Android package: `com.thegwchr.fuzzy`
- DEX files: `classes.dex` through `classes5.dex`
- ARM64 libraries include `libopeniv.so`, `libfile_redirect_hook.so`, `libshv.so`, `libgtav.so`, `libhook_impl.so`, and `libmain_hook.so`.

## OpenIV-related code found

The DEX data contains the descriptor `com.openiv.gtavloader.MainActivity`, UI strings such as `OpenIV GTA V Mods`, `btn_enable_mods`, `btn_disable_mods`, and code strings referring to the `game/mods` directory and RPF editor functions.

The binary Android manifest declares `com.openiv.gtavloader.BhaiMenuService`, but does **not** declare `com.openiv.gtavloader.MainActivity` or an OpenIV mod-import activity. The declared app activities are the GTA launcher, update activity, and native game activity.

This means OpenIV-related code/resources are present in the APK, but the separate OpenIV screen shown by the user is not proven to be launchable as an activity inside the GTA app. Do not assume the screen is integrated just because its DEX strings exist.

## Mod-import integration status

The existing FuelBridge repository contains a host-launchable `ImportedModManagerActivity` and safe ZIP/loose-file import core. The activity is not part of the target APK manifest and currently stores imported content in the host app's private files directory. It does not install DLCs into the game's `game/mods` tree, apply OIV operations, or load ASI/native plugins.

## Next required work

1. Verify the target app's actual game-data directory and the redirect hook's accepted path layout.
2. Add a safe, explicit import destination mapper for supported GTA Android DLC/package layouts.
3. Keep ZIP extraction separate from game installation; validate a package before copying anything into game data.
4. Add reversible install/uninstall with backups and per-mod state.
5. Integrate the manager activity into the target app's launcher/manifest only after the APK patching and signing pipeline is available.
6. Do not claim ASI/.so runtime support until a compatible Android ARM64 load path is verified.

## Limitations

This audit inspects the APK archive, binary manifest, DEX string/class references, and native library filenames. It does not decompile all bytecode or reverse engineer native hook behavior. No APK modifications or rebuilds were performed as part of this audit.
