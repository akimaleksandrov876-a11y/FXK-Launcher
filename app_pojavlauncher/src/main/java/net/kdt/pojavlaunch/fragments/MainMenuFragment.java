package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.mcVersionSpinner;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.fxk.FxkModInstaller;
import net.kdt.pojavlaunch.fxk.FxkOptimization;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;

public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";

    private mcVersionSpinner mVersionSpinner;
    private TextView mProfileSummary;
    private TextView mRendererSummary;
    private TextView mRamSummary;
    private TextView mModsSummary;

    public MainMenuFragment() {
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mVersionSpinner = view.findViewById(R.id.mc_version_spinner);
        ImageButton editProfileButton = view.findViewById(R.id.edit_profile_button);
        Button playButton = view.findViewById(R.id.play_button);
        View optimizationButton = view.findViewById(R.id.optimization_button);

        mProfileSummary = view.findViewById(R.id.fxk_profile_summary);
        mRendererSummary = view.findViewById(R.id.fxk_renderer_summary);
        mRamSummary = view.findViewById(R.id.fxk_ram_summary);
        mModsSummary = view.findViewById(R.id.fxk_mods_summary);

        mVersionSpinner.setOnProfileSelectionChangedListener(this::refreshSummary);
        editProfileButton.setOnClickListener(v -> mVersionSpinner.openProfileEditor(requireActivity()));
        playButton.setOnClickListener(v -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));
        optimizationButton.setOnClickListener(v -> showOptimizationDialog());
        refreshSummary();
    }

    private void showOptimizationDialog() {
        String[] actions = new String[]{
                getString(R.string.fxk_opt_apply),
                getString(R.string.fxk_opt_mods)
        };
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.fxk_opt_title)
                .setMessage(R.string.fxk_opt_message)
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        FxkOptimization.applyRealmeC35Preset(requireContext());
                        refreshSummary();
                        Toast.makeText(requireContext(), R.string.fxk_opt_preset_applied, Toast.LENGTH_LONG).show();
                    } else {
                        installOptimizationMods();
                    }
                })
                .setNegativeButton(R.string.fxk_opt_close, null)
                .show();
    }

    private void installOptimizationMods() {
        String versionId = FxkOptimization.getSelectedVersionId();
        final FxkModInstaller.Target target = FxkModInstaller.resolveTarget(versionId);
        if (target == null) {
            Toast.makeText(requireContext(), R.string.fxk_mods_no_loader, Toast.LENGTH_LONG).show();
            return;
        }
        final Context appContext = requireContext().getApplicationContext();
        File gameDir = FxkOptimization.getCurrentGameDir();
        Toast.makeText(requireContext(), getString(R.string.fxk_mods_starting, target.displayName()),
                Toast.LENGTH_LONG).show();
        FxkModInstaller.installAsync(gameDir, target, (message, success) -> {
            Context context = isAdded() ? requireContext() : appContext;
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
            if (isAdded()) refreshSummary();
        });
    }

    private void refreshSummary() {
        if (mProfileSummary == null) return;
        String versionId = "";
        String profileName = "";
        MinecraftProfile profile = null;
        try {
            LauncherProfiles.load();
            String currentProfile = LauncherPreferences.DEFAULT_PREF.getString(
                    LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
            if (LauncherProfiles.mainProfileJson != null
                    && LauncherProfiles.mainProfileJson.profiles != null
                    && Tools.isValidString(currentProfile)) {
                profile = LauncherProfiles.mainProfileJson.profiles.get(currentProfile);
                if (profile != null) {
                    versionId = profile.lastVersionId == null ? "" : profile.lastVersionId;
                    profileName = Tools.isValidString(profile.name) ? profile.name : currentProfile;
                }
            }
        } catch (Throwable ignored) {
            // Profiles may not be ready yet
        }

        if (!Tools.isValidString(versionId)) {
            mProfileSummary.setText(R.string.fxk_summary_no_profile);
        } else {
            if (!Tools.isValidString(profileName)) profileName = versionId;
            mProfileSummary.setText(getString(R.string.fxk_summary_version, profileName, versionId));
        }

        String rendererId = FxkOptimization.resolveRenderer(requireContext(), versionId, profile);
        boolean autoSelected = LauncherPreferences.PREF_AUTO_RENDERER
                && (profile == null || !Tools.isValidString(profile.pojavRendererName));
        String rendererName = FxkOptimization.getRendererDisplayName(rendererId);
        mRendererSummary.setText(getString(
                autoSelected ? R.string.fxk_summary_renderer_auto : R.string.fxk_summary_renderer,
                rendererName));

        int resolutionPercent = Math.round(LauncherPreferences.PREF_SCALE_FACTOR * 100f);
        mRamSummary.setText(getString(R.string.fxk_summary_ram,
                LauncherPreferences.PREF_RAM_ALLOCATION, resolutionPercent));

        FxkModInstaller.Target target = FxkModInstaller.resolveTarget(versionId);
        if (target == null) {
            mModsSummary.setText(R.string.fxk_summary_mods_plain);
        } else {
            mModsSummary.setText(getString(R.string.fxk_summary_mods_ready, target.displayName()));
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        mVersionSpinner.reloadProfiles();
        refreshSummary();
    }
}
