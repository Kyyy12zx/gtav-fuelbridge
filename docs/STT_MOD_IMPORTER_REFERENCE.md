# GTA5_STT_v1.1_menyoo.apk — importer reference findings

This note records observations from the user-provided APK archive. It is a behavior/architecture reference only; no proprietary DEX classes or native libraries are copied into this repository.

## Verified archive contents

- APK archive opens and passes ZIP integrity check.
- Package paths and DEX descriptors use `com.thegwchr.fuzzy`, matching the target GTA APK discussed for this project.
- Five DEX files are present.
- ARM64 native libraries include `libgtav.so`, `libmenyoo.so`, `libtrainerbridge.so`, `libfuel.so`, plus hook libraries.
- DEX strings identify `ModImporterActivity`, `ModsScreen`, `ModCore`, `Replacer`, and `Rpf7`.
- The launcher exposes an Android document picker using `android.intent.action.OPEN_DOCUMENT` and accepts ZIP formats.

## Importer behavior indicated by the APK

The embedded importer is substantially more capable than the current pure-Java ZIP importer:

1. **Add-on packs:** accepts a ZIP containing `dlc.rpf` (or an appropriate root `dlcpacks` structure), adapts PC `x64/` paths to Android paths, places packs under the game's Android DLC directory, and updates the DLC list.
2. **Loose vehicle/ped files:** recognizes selected GTA asset types such as `.yft`, `.ytd`, `.ydd`, `.ymt`, and `.meta`; builds a DLC pack for supported combinations.
3. **Replacement mods:** finds matching game files and replaces content inside game archives while keeping originals for OFF/restore.
4. **Mod management:** UI strings show installed/added mods, ON/OFF state, remove, restore-original, and import actions.
5. **Safety/limits:** strings indicate archive validation, encrypted-entry rejection, capped file reads, duplicate handling, and a loose-file limit around 200 MB.
6. **Game integration:** native strings indicate the trainer mounts imported DLC packs in-game and displays add-on models in its Mods menu after restart.

Important limitations stated by the reference itself:
- Some asset types (including weapon `.ydr` and streamed peds in subfolders) are not supported by that importer.
- Replacement/import requires the game to be closed.
- Running launcher Download/Update afterward can overwrite modified game files.
- A listed/imported mod is not necessarily available in-game if its pack did not mount.

## What this means for this repository

The reference confirms that the feature the user wants already exists in this related APK build. The current `ModInstaller` in this repository is only a safe ZIP-to-private-folder importer; it does **not** implement RPF7 editing, DLC pack construction, game-file replacement/restore, DLC list updates, or the native trainer's mod catalog.

Recommended clean-room port order:
1. Recreate the Android SAF picker and importer screen flow.
2. Port/reimplement archive inspection and supported loose-file collection with strict bounds.
3. Implement DLC pack construction and Android path adaptation.
4. Implement reversible replacement with backups and a transaction/rollback journal.
5. Connect the installed-pack registry to the existing trainer/native mount interface only after its ABI and game-version checks are verified.

Do not copy `libmenyoo.so`, `libtrainerbridge.so`, `libgsl_alloc_hook.so`, or decompiled proprietary app classes from this reference. Reimplement behavior in independently written code and preserve applicable licensing/permissions. Do not claim the current target APK has been modified or that this repository's implementation can yet mount packs.
