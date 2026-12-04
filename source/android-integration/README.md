# Android SAF adapter (host-module source)

```java
// Register once in an Activity or Fragment:
private final ActivityResultLauncher<String[]> pickMod =
    registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
        if (uri == null) return; // user cancelled
        // Run file I/O off the main thread.
        executor.execute(() -> {
            try {
                SafModImport.importZip(getContentResolver(), uri,
                    getCacheDir(), new File(getFilesDir(), "mods/imported"),
                    "my-mod", "My Mod");
            } catch (IOException error) {
                // Show a user-readable error on the main thread.
            }
        });
    });

// Open the system picker:
pickMod.launch(new String[] { "application/zip", "application/octet-stream" });
```

Place `SafModImport.java` in the Android host module and include the pure-Java core dependency. The helper uses `ContentResolver` and `OpenableColumns.DISPLAY_NAME`, then delegates extraction and limits to `ModImportCoordinator`.

This repository's `source` module is currently a Java library, not an Android application. The adapter is a host-integration source example and is not part of the current Java compilation. There is no Activity, manifest, Android Gradle Plugin, or target APK source here to wire the picker into. Do not treat this helper as already present in the installed GTA APK.
