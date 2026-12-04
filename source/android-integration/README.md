# Android SAF adapter (host-module source)

This adapter connects Android's Storage Access Framework to the mod-import core and is packaged as an Android library (AAR). It does **not** modify or patch the original GTA APK by itself.

## 1. Add the adapter

Copy `SafModImport.java` into the Android host module at:

`com/thegwchr/fuzzy/mods/android/SafModImport.java`

The host module must depend on the repository's pure-Java core. Keep this Android-specific source outside the current `source` Java-library source set.

## 2. Open the system document picker

Use a broad MIME filter because Android providers do not consistently register RAR/OIV/ASI MIME types:

```java
private final ActivityResultLauncher<String[]> modPicker =
    registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
        if (uri == null) return;

        importExecutor.execute(() -> {
            try {
                SafModImport.SelectedModInfo info = SafModImport.inspectSelected(
                    requireContext().getContentResolver(),
                    uri,
                    requireContext().getCacheDir()
                );
                // Show info.displayName and info.format.
                // Show info.zip.message for ZIP, or OIV summary fields for OIV.
                // RAR is identified only; do not report it as installed.
            } catch (IOException error) {
                // Post a readable error on the UI thread.
            }
        });
    });

// From a button click:
modPicker.launch(new String[] { "*/*" });
```

Required imports for the example:

```java
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
```

Run inspection/import work on a background executor, not the Android main/UI thread. The selected file is staged in app-private cache, limited to 128 MiB, and removed after inspection.

For the currently supported ZIP-only private-folder import, call `SafModImport.importZip(...)` after the user confirms the package. Refresh the visible list using `ModInstaller.list(new File(getFilesDir(), "mods/imported"))`. Enable/disable and uninstall actions are provided by `ModInstaller.setEnabled(...)` and `ModInstaller.uninstall(...)`.

## 3. Current limitations

- `android-integration` builds as a reusable Android library AAR; it is not a complete application.
- There is no original GTA Activity/menu source in this repository, so the AAR is not yet connected to the installed GTA APK.
- Build it with `gradle -p source :android-integration:assembleRelease`; the output is `source/android-integration/build/outputs/aar/android-integration-release.aar`.
- The example uses app-private storage. It does not write into GTA's protected native-library directory.
- ZIP inspection and private-folder extraction exist; neither installs DLC into the game.
- RAR4/RAR5 are signature-detected only; decompression/extraction is not implemented.
- OIV manifests can be inspected read-only; their install operations are not applied.
- ASI and `.so` files can be identified/copied as inert data. No plugin is loaded or executed.
- Automatic game destination mapping, RPF editing, DLC list updates, and direct ASI/native loading are not implemented.

Windows PC ASI plugins and ScriptHookVDotNet assemblies are not Android ARM64 plugins. Do not describe a mod as running merely because it appears in the imported list.
