package net.kdt.pojavlaunch.prefs.screens;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.preference.ListPreference;
import androidx.preference.Preference;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.fxk.FxkThemeManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Appearance settings: themes, launcher background and language (PC FXK Visuals style). */
public class LauncherPreferenceAppearanceFragment extends LauncherPreferenceFragment {
    private static final int MAX_BACKGROUND_BYTES = 25 * 1024 * 1024;

    private final ActivityResultLauncher<String> mBackgroundPicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(), this::onImagePicked);

    @Override
    public void onCreatePreferences(Bundle b, String str) {
        addPreferencesFromResource(R.xml.pref_appearance);
        Preference pick = findPreference("fxk_background_custom_pick");
        if (pick != null) {
            pick.setOnPreferenceClickListener(preference -> {
                try {
                    mBackgroundPicker.launch("image/*");
                } catch (Throwable throwable) {
                    Toast.makeText(requireContext(),
                            getString(R.string.fxk_custom_bg_error, String.valueOf(throwable.getMessage())),
                            Toast.LENGTH_LONG).show();
                }
                return true;
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        updateCustomBackgroundSummary();
    }

    private void updateCustomBackgroundSummary() {
        if (getContext() == null) return;
        Preference pick = findPreference("fxk_background_custom_pick");
        if (pick == null) return;
        File file = FxkThemeManager.getCustomBackgroundFile(requireContext());
        if (file.isFile() && file.length() > 0) {
            pick.setSummary(getString(R.string.fxk_pref_appearance_custom_bg_selected, file.getName()));
        } else {
            pick.setSummary(R.string.fxk_pref_appearance_custom_bg_none);
        }
    }

    private void onImagePicked(Uri uri) {
        if (uri == null || getContext() == null) return;
        final Context appContext = requireContext().getApplicationContext();
        final File target = FxkThemeManager.getCustomBackgroundFile(appContext);
        PojavApplication.sExecutorService.execute(() -> {
            String error = null;
            try {
                File temp = new File(target.getParentFile(), target.getName() + ".part");
                long total = 0;
                try (InputStream in = appContext.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new java.io.IOException("Stream is null");
                    try (OutputStream out = new FileOutputStream(temp)) {
                        byte[] buffer = new byte[32768];
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            total += read;
                            if (total > MAX_BACKGROUND_BYTES) throw new java.io.IOException("Image is too large");
                            out.write(buffer, 0, read);
                        }
                    }
                }
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(temp.getAbsolutePath(), bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    temp.delete();
                    throw new java.io.IOException("Not an image");
                }
                if (target.exists()) target.delete();
                if (!temp.renameTo(target)) {
                    try (InputStream in = new java.io.FileInputStream(temp);
                         OutputStream out = new FileOutputStream(target)) {
                        byte[] buffer = new byte[32768];
                        int read;
                        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                    }
                    temp.delete();
                }
                if (!(target.isFile() && target.length() > 0)) throw new java.io.IOException("Save failed");
            } catch (Throwable throwable) {
                error = String.valueOf(throwable.getMessage());
            }
            final String finalError = error;
            Tools.runOnUiThread(() -> {
                if (!isAdded()) return;
                if (finalError != null) {
                    Toast.makeText(requireContext(),
                            getString(R.string.fxk_custom_bg_error, finalError), Toast.LENGTH_LONG).show();
                    return;
                }
                SharedPreferences prefs = FxkThemeManagerPrefs(requireContext());
                prefs.edit().putString(FxkThemeManager.PREF_BACKGROUND, "custom").apply();
                ListPreference backgroundPref = findPreference("fxk_background");
                if (backgroundPref != null) backgroundPref.setValue("custom");
                updateCustomBackgroundSummary();
                View root = getView();
                if (root != null) FxkThemeManager.applyToPreferenceRoot(root);
                Toast.makeText(requireContext(), R.string.fxk_custom_bg_saved, Toast.LENGTH_SHORT).show();
            });
        });
    }

    private static SharedPreferences FxkThemeManagerPrefs(Context context) {
        return net.kdt.pojavlaunch.prefs.LauncherPreferences.DEFAULT_PREF != null
                ? net.kdt.pojavlaunch.prefs.LauncherPreferences.DEFAULT_PREF
                : androidx.preference.PreferenceManager.getDefaultSharedPreferences(context);
    }
}
