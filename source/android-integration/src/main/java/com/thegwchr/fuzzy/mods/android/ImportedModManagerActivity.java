package com.thegwchr.fuzzy.mods.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.thegwchr.fuzzy.mods.ModInstaller;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Optional host-launchable screen for managing imported ZIP archives.
 * This manages private imported data only; it does not activate mods in GTA.
 */
public final class ImportedModManagerActivity extends Activity {
    private static final int PICK_MOD = 4107;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout content;
    private TextView status;
    private File modsRoot;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        modsRoot = new File(getFilesDir(), "mods/imported");
        buildScreen();
        refresh();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        content.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Imported Mods");
        title.setTextSize(22);
        content.addView(title);

        TextView note = new TextView(this);
        note.setText("ZIP disimpan di ruang privat aplikasi. Status ON/OFF hanya mengatur daftar impor; mod belum dimuat ke GTA.");
        note.setTextSize(14);
        content.addView(note);

        Button add = new Button(this);
        add.setText("Pilih file ZIP");
        add.setOnClickListener(v -> pickZip());
        content.addView(add);

        status = new TextView(this);
        status.setTextSize(14);
        content.addView(status);

        scroll.addView(content);
        setContentView(scroll);
    }

    private void pickZip() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                "application/zip", "application/x-zip-compressed", "application/octet-stream"
        });
        startActivityForResult(intent, PICK_MOD);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_MOD || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        if ((data.getFlags() & Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0
                && (data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0) {
            try {
                getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // A provider may grant only a temporary read permission.
            }
        }
        status.setText("Mengimpor ZIP...");
        worker.execute(() -> {
            try {
                String display = queryName(uri);
                String id = makeId(display);
                ModInstaller.InstalledMod mod = SafModImport.importZip(
                        getContentResolver(), uri, getCacheDir(), modsRoot, id, displayName(display));
                runOnUiThread(() -> {
                    status.setText("Berhasil diimpor: " + mod.name + " (" + mod.files + " file). Belum dipasang ke GTA.");
                    refresh();
                });
            } catch (Exception error) {
                showError("Impor gagal: " + safeMessage(error));
            }
        });
    }

    private String queryName(android.net.Uri uri) throws java.io.IOException {
        try (android.database.Cursor cursor = getContentResolver().query(uri,
                new String[] { android.provider.OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int col = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (col >= 0) {
                    String name = cursor.getString(col);
                    if (name != null && !name.trim().isEmpty()) return name;
                }
            }
        }
        throw new java.io.IOException("Nama file tidak tersedia");
    }

    private String makeId(String filename) {
        String base = filename.replaceFirst("(?i)\\.zip$", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_-]+", "-").replaceAll("^-+|-+$", "");
        if (base.isEmpty()) base = "mod";
        if (base.length() > 32) base = base.substring(0, 32);
        return base + "-" + Long.toString(System.currentTimeMillis(), 36);
    }

    private String displayName(String filename) {
        String name = filename.replaceFirst("(?i)\\.zip$", "").trim();
        if (name.isEmpty()) return "Imported mod";
        return name.length() > 80 ? name.substring(0, 80) : name;
    }

    private void refresh() {
        worker.execute(() -> {
            try {
                List<ModInstaller.InstalledMod> mods = ModInstaller.list(modsRoot);
                runOnUiThread(() -> render(mods));
            } catch (Exception error) {
                showError("Tidak bisa membaca daftar: " + safeMessage(error));
            }
        });
    }

    private void render(List<ModInstaller.InstalledMod> mods) {
        // Keep the two explanatory controls at the top; replace only generated rows.
        while (content.getChildCount() > 4) content.removeViewAt(4);
        if (mods.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada ZIP yang diimpor.");
            content.addView(empty);
            return;
        }
        for (ModInstaller.InstalledMod mod : mods) {
            TextView label = new TextView(this);
            label.setText(mod.name + "\\n" + mod.files + " file • " +
                    (mod.enabled ? "ON (daftar impor)" : "OFF (daftar impor)") +
                    "\\nBelum dimuat ke GTA");
            label.setTextSize(16);
            label.setPadding(0, dp(12), 0, dp(4));
            content.addView(label);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            Button toggle = new Button(this);
            toggle.setText(mod.enabled ? "Nonaktifkan" : "Aktifkan");
            toggle.setOnClickListener(v -> mutate(mod.id, !mod.enabled, false));
            actions.addView(toggle);

            Button remove = new Button(this);
            remove.setText("Hapus");
            remove.setOnClickListener(v -> mutate(mod.id, false, true));
            actions.addView(remove);
            content.addView(actions);
        }
    }

    private void mutate(String id, boolean enabled, boolean uninstall) {
        worker.execute(() -> {
            try {
                if (uninstall) ModInstaller.uninstall(modsRoot, id);
                else ModInstaller.setEnabled(modsRoot, id, enabled);
                refresh();
            } catch (Exception error) {
                showError("Aksi gagal: " + safeMessage(error));
            }
        });
    }

    private void showError(String message) {
        runOnUiThread(() -> status.setText(message));
    }

    private String safeMessage(Exception error) {
        String message = error.getMessage();
        return message == null ? error.getClass().getSimpleName() : message;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
