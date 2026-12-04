# Android SAF adapter (host-module source)

This adapter connects Android's Storage Access Framework to the pure-Java import core. It does **not** modify or patch the original GTA APK by itself.

## 1. Add the adapter

Copy `SafModImport.java` into the Android host module at:

`com/thegwchr/fuzzy/mods/android/SafModImport.java`

The host module must depend on the repository's pure-Java core. Keep this Android-specific source outside the current `source` Java-library source set.

## 2. Open the system document picker

Example for an AndroidX Activity or Fragment:

```java
private final ExecutorService importExecutor = Executors.newSingleThreadExecutor();

private final ActivityResultLauncher<String[]> zipPicker =
    registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
        if (uri == null) return; // user cancelled

        importExecutor.execute(() -> {
            try {
                SafModImport.importZip(
                    requireContext().getContentResolver(),
                    uri,
                    requireContext().getCacheDir(),
                    new File(requireContext().getFilesDir(), "mods/imported"),
                    "my-mod",
                    "My Mod"
                );
                // Post a success message and refresh the mod list on the UI thread.
            } catch (IOException error) {
                // Post a readable error on the UI thread.
            }
        });
    });

// From a button click:
zipPicker.launch(new String[] { "application/zip", "application/octet-stream" });
```

Required imports for the example:

```java
import android.net.Uri;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
```

Do not run extraction on the Android main/UI thread. Refresh the visible list using `ModInstaller.list(new File(getFilesDir(), "mods/imported"))` after a successful import. Enable/disable and uninstall actions are provided by `ModInstaller.setEnabled(...)` and `ModInstaller.uninstall(...)`.

## 3. Current limitations

- The current repository's `source` module is a Java library, not an Android application.
- There is no Android manifest, Activity, menu source, or Android Gradle Plugin module here to connect the picker to the installed GTA APK.
- The example uses app-private storage. It does not write into GTA's protected native-library directory.
- ZIP extraction/import is not ASI/native execution. A copied `.asi` or `.so` is inert until a compatible ARM64 loader and verified game-thread integration exist.
- RAR/OIV, automatic game destination mapping, and direct ASI/native loading are not implemented.

The helper delegates file-size checks, staging, archive path validation, and extraction to `ModImportCoordinator` and `ModInstaller`. Do not describe a mod as running merely because it appears in the imported list.
