package com.thegwchr.fuzzy.mods.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.thegwchr.fuzzy.mods.ModImportCoordinator;
import com.thegwchr.fuzzy.mods.ModInstaller;

import java.io.File;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Host-launchable import screen. Imported files remain inert data until a
 * separately verified game installation/runtime integration exists.
 */
public final class ImportedModManagerActivity extends Activity {
    private static final int PICK_ZIP = 4107;
    private static final int PICK_LOOSE = 4108;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout content;
    private TextView status;
    private File modsRoot;
    private File looseRoot;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        modsRoot = new File(getFilesDir(), "mods/imported");
        looseRoot = new File(getFilesDir(), "mods/imported-files");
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
        note.setText("ZIP dan file mod disimpan di ruang privat aplikasi. ON/OFF hanya mengatur daftar ZIP. File ASI/SO dan aset belum dimuat atau dipasang ke GTA.");
        note.setTextSize(14);
        content.addView(note);

        Button addZip = new Button(this);
        addZip.setText("Impor ZIP");
        addZip.setOnClickListener(v -> pick(PICK_ZIP));
        content.addView(addZip);

        Button addLoose = new Button(this);
        addLoose.setText("Impor file mod (.asi/.so/.yft/.ytd/.ydd/.ymt/.meta/.ydr)");
        addLoose.setOnClickListener(v -> pick(PICK_LOOSE));
        content.addView(addLoose);

        status = new TextView(this);
        status.setTextSize(14);
        content.addView(status);

        scroll.addView(content);
        setContentView(scroll);
    }

    private void pick(int requestCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
                "application/zip", "application/x-zip-compressed",
                "application/octet-stream", "application/x-rar-compressed",
                "application/vnd.rar", "application/xml", "text/xml"
        });
        startActivityForResult(intent, requestCode);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode != PICK_ZIP && requestCode != PICK_LOOSE)
                || resultCode != RESULT_OK || data == null || data.getData() == null) return;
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
        status.setText(requestCode == PICK_ZIP ? "Mengimpor ZIP..." : "Mengimpor file...");
        worker.execute(() -> {
            try {
                String display = queryName(uri);
                if (requestCode == PICK_ZIP) {
                    String id = makeId(display);
                    ModInstaller.InstalledMod mod = SafModImport.importZip(
                            getContentResolver(), uri, getCacheDir(), modsRoot, id, displayName(display));
                    runOnUiThread(() -> {
                        status.setText("ZIP diimpor: " + mod.name + " (" + mod.files
                                + " file). Belum dipasang ke GTA.");
                        refresh();
                    });
                } else {
                    File imported;
                    try (InputStream input = getContentResolver().openInputStream(uri)) {
                        imported = ModImportCoordinator.importLooseFile(
                                input, display, getCacheDir(), looseRoot);
                    }
                    runOnUiThread(() -> {
                        status.setText("File disimpan: " + imported.getName()
                                + ". Belum dimuat atau dipasang ke GTA.");
                        refresh();
                    });
                }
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
                File[] loose = looseRoot.listFiles(File::isFile);
                runOnUiThread(() -> render(mods, loose == null ? new File[0] : loose));
            } catch (Exception error) {
                showError("Tidak bisa membaca daftar: " + safeMessage(error));
            }
        });
    }

    private void render(List<ModInstaller.InstalledMod> mods, File[] loose) {
        // Preserve title, note, import buttons and status.
        while (content.getChildCount() > 5) content.removeViewAt(5);
        TextView looseHeader = new TextView(this);
        looseHeader.setText("File mod tersimpan (" + loose.length + ") — data saja");
        looseHeader.setTextSize(16);
        content.addView(looseHeader);
        for (File file : loose) {
            TextView row = new TextView(this);
            row.setText("• " + file.getName() + " — belum dipasang");
            content.addView(row);
        }
        TextView zipHeader = new TextView(this);
        zipHeader.setText("Paket ZIP (" + mods.size() + ")");
        zipHeader.setTextSize(16);
        content.addView(zipHeader);
        if (mods.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada ZIP yang diimpor.");
            content.addView(empty);
        }
        for (ModInstaller.InstalledMod mod : mods) {
            TextView label = new TextView(this);
            label.setText(mod.name + "\\n" + mod.files + " file • "
                    + (mod.enabled ? "ON (daftar impor)" : "OFF (daftar impor)")
                    + "\\nBelum dimuat ke GTA");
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
