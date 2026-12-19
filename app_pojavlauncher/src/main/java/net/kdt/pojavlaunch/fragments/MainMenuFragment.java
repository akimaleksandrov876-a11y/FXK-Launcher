package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.fxk.FxkContent;
import net.kdt.pojavlaunch.fxk.FxkOptimization;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * PC-style FXK Visuals main menu: sidebar navigation, hero card with RAM control,
 * content sections fed by the real game directory and the bottom play bar.
 */
public class MainMenuFragment extends Fragment implements FxkContent.Listener {
    public static final String TAG = "MainMenuFragment";

    private static final int SECTION_HOME = 0;
    private static final int SECTION_MODS = 1;
    private static final int SECTION_RESOURCES = 2;
    private static final int SECTION_SHADERS = 3;
    private static final int SECTION_BUILDS = 4;
    private static final int SECTION_SKINS = 5;

    private static final int RAM_MIN_MB = 512;
    private static final int RAM_STEP_MB = 512;
    private static final int RAM_MAX_STEPS = 23; // up to 12288 MB

    private final TextView[] mNavViews = new TextView[6];
    private TextView mGreeting;
    private TextView mFooterStats;
    private TextView mRamValue;
    private SeekBar mRamSeekBar;
    private TextView mVersionName;
    private TextView mVersionMeta;
    private TextView mVersionRenderer;
    private TextView mStatus;
    private View mStatusDot;
    private TextView mPlayButton;
    private View mSectionHome;
    private View mSectionContent;
    private TextView mSectionTitle;
    private TextView mSectionSubtitle;
    private LinearLayout mSectionList;

    private int mCurrentSection = SECTION_HOME;
    private boolean mBindingRam = false;
    private boolean mContentReady = false;

    public MainMenuFragment() {
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mNavViews[0] = view.findViewById(R.id.fxk_nav_home);
        mNavViews[1] = view.findViewById(R.id.fxk_nav_mods);
        mNavViews[2] = view.findViewById(R.id.fxk_nav_resources);
        mNavViews[3] = view.findViewById(R.id.fxk_nav_shaders);
        mNavViews[4] = view.findViewById(R.id.fxk_nav_builds);
        mNavViews[5] = view.findViewById(R.id.fxk_nav_skins);

        mGreeting = view.findViewById(R.id.fxk_greeting);
        mFooterStats = view.findViewById(R.id.fxk_footer_stats);
        mRamValue = view.findViewById(R.id.fxk_ram_value);
        mRamSeekBar = view.findViewById(R.id.fxk_ram_seekbar);
        mVersionName = view.findViewById(R.id.fxk_version_name);
        mVersionMeta = view.findViewById(R.id.fxk_version_meta);
        mVersionRenderer = view.findViewById(R.id.fxk_version_renderer);
        mStatus = view.findViewById(R.id.fxk_status);
        mStatusDot = view.findViewById(R.id.fxk_status_dot);
        mPlayButton = view.findViewById(R.id.play_button);
        mSectionHome = view.findViewById(R.id.fxk_section_home);
        mSectionContent = view.findViewById(R.id.fxk_section_content);
        mSectionTitle = view.findViewById(R.id.fxk_section_title);
        mSectionSubtitle = view.findViewById(R.id.fxk_section_subtitle);
        mSectionList = view.findViewById(R.id.fxk_section_list);

        for (int i = 0; i < mNavViews.length; i++) {
            final int section = i;
            mNavViews[i].setOnClickListener(v -> selectSection(section));
        }

        View openFolder = view.findViewById(R.id.fxk_open_folder);
        openFolder.setOnClickListener(v -> openGameFolder());
        View sectionAction = view.findViewById(R.id.fxk_section_action);
        sectionAction.setOnClickListener(v -> openGameFolder());

        View settingsButton = view.findViewById(R.id.fxk_settings_button);
        settingsButton.setOnClickListener(v -> {
            View topSettings = requireActivity().findViewById(R.id.setting_button);
            if (topSettings != null) topSettings.performClick();
        });

        mPlayButton.setOnClickListener(v -> {
            if (!mContentReady) {
                Toast.makeText(requireContext(), R.string.fxk_play_preparing, Toast.LENGTH_SHORT).show();
                return;
            }
            ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
        });

        mRamSeekBar.setMax(RAM_MAX_STEPS);
        mRamSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || mBindingRam) return;
                int ramMb = RAM_MIN_MB + progress * RAM_STEP_MB;
                LauncherPreferences.DEFAULT_PREF.edit().putInt("allocation", ramMb).apply();
                LauncherPreferences.PREF_RAM_ALLOCATION = ramMb;
                updateRamLabel(ramMb);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        bindRamValue(LauncherPreferences.PREF_RAM_ALLOCATION);
        selectSection(SECTION_HOME);
        refreshHeader();
        refreshVersionCard();

        mContentReady = FxkContent.isReady();
        applyContentState(mContentReady, FxkContent.getStatus(),
                FxkContent.getInstalledModsCount(), FxkContent.getTotalModsCount());
        FxkContent.ensureContentAsync(requireContext().getApplicationContext(), this);
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshHeader();
        refreshVersionCard();
        if (mSectionList != null && mCurrentSection != SECTION_HOME) {
            populateSection(mCurrentSection);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mGreeting = null;
        mFooterStats = null;
        mRamValue = null;
        mRamSeekBar = null;
        mVersionName = null;
        mVersionMeta = null;
        mVersionRenderer = null;
        mStatus = null;
        mStatusDot = null;
        mPlayButton = null;
        mSectionHome = null;
        mSectionContent = null;
        mSectionTitle = null;
        mSectionSubtitle = null;
        mSectionList = null;
    }

    @Override
    public void onContentState(boolean ready, String status, int installedMods, int totalMods) {
        mContentReady = ready;
        if (mStatus == null) return;
        applyContentState(ready, status, installedMods, totalMods);
        if (mSectionList != null && mCurrentSection != SECTION_HOME) {
            populateSection(mCurrentSection);
        }
    }

    private void applyContentState(boolean ready, String status, int installedMods, int totalMods) {
        if (mPlayButton != null) mPlayButton.setEnabled(ready);
        if (mStatusDot != null) {
            mStatusDot.setBackgroundResource(ready ? R.drawable.fxk_dot_green : R.drawable.fxk_dot_pending);
        }
        if (mStatus != null) {
            if (ready) {
                mStatus.setText(R.string.fxk_status_ready);
            } else {
                mStatus.setText(Tools.isValidString(status) ? status : getString(R.string.fxk_status_preparing));
            }
        }
        if (mFooterStats != null) mFooterStats.setText(FxkContent.getFooterStats());
    }

    private void refreshHeader() {
        if (mGreeting == null) return;
        String account = FxkContent.getCurrentAccountName(requireContext());
        try {
            String current = PojavProfile.getCurrentProfileName(requireContext());
            if (Tools.isValidString(current)) account = current;
        } catch (Throwable ignored) {
        }
        mGreeting.setText(getString(R.string.fxk_welcome, account));
        if (mFooterStats != null) mFooterStats.setText(FxkContent.getFooterStats());
    }

    private void refreshVersionCard() {
        if (mVersionMeta == null) return;
        String versionId = FxkContent.VERSION_ID;
        MinecraftProfile profile = null;
        try {
            LauncherProfiles.load();
            String currentProfile = LauncherPreferences.DEFAULT_PREF.getString(
                    LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
            if (LauncherProfiles.mainProfileJson != null
                    && LauncherProfiles.mainProfileJson.profiles != null
                    && Tools.isValidString(currentProfile)) {
                profile = LauncherProfiles.mainProfileJson.profiles.get(currentProfile);
                if (profile != null && Tools.isValidString(profile.lastVersionId)) {
                    versionId = profile.lastVersionId;
                }
            }
        } catch (Throwable ignored) {
        }
        String profileName = profile != null && Tools.isValidString(profile.name)
                ? profile.name : getString(R.string.fxk_version_name);
        mVersionName.setText(profileName);
        mVersionMeta.setText(R.string.fxk_version_meta);
        String rendererId = FxkOptimization.resolveRenderer(requireContext(), versionId, profile);
        mVersionRenderer.setText("Рендер: " + FxkOptimization.getRendererDisplayName(rendererId));
    }

    private void bindRamValue(int ramMb) {
        int clamped = Math.max(RAM_MIN_MB, Math.min(RAM_MIN_MB + RAM_MAX_STEPS * RAM_STEP_MB, ramMb));
        int progress = Math.round((clamped - RAM_MIN_MB) / (float) RAM_STEP_MB);
        mBindingRam = true;
        mRamSeekBar.setProgress(progress);
        mBindingRam = false;
        updateRamLabel(clamped);
    }

    private void updateRamLabel(int ramMb) {
        if (mRamValue == null) return;
        String value;
        if (ramMb % 1024 == 0) {
            value = String.valueOf(ramMb / 1024);
        } else {
            value = String.format(Locale.ROOT, "%.1f", ramMb / 1024f);
        }
        mRamValue.setText(getString(R.string.fxk_memory_value, value));
    }

    private void openGameFolder() {
        try {
            File gameDir = FxkContent.getGameDir();
            if (!gameDir.exists()) gameDir.mkdirs();
            Tools.openPath(requireContext(), gameDir, false);
        } catch (Throwable throwable) {
            Toast.makeText(requireContext(), String.valueOf(throwable.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void selectSection(int section) {
        mCurrentSection = section;
        for (int i = 0; i < mNavViews.length; i++) {
            boolean active = i == section;
            mNavViews[i].setBackgroundResource(active ? R.drawable.fxk_nav_active : R.drawable.fxk_nav_item);
            mNavViews[i].setTextColor(ContextCompat.getColor(requireContext(),
                    active ? R.color.fxk_text_primary : R.color.fxk_text_muted));
        }
        if (mSectionHome == null) return;
        if (section == SECTION_HOME) {
            mSectionHome.setVisibility(View.VISIBLE);
            mSectionContent.setVisibility(View.GONE);
        } else {
            mSectionHome.setVisibility(View.GONE);
            mSectionContent.setVisibility(View.VISIBLE);
            populateSection(section);
        }
    }

    private void populateSection(int section) {
        if (mSectionList == null) return;
        mSectionList.removeAllViews();
        switch (section) {
            case SECTION_MODS:
                mSectionTitle.setText(R.string.fxk_section_mods_title);
                mSectionSubtitle.setText(R.string.fxk_section_mods_subtitle);
                populateMods();
                break;
            case SECTION_RESOURCES:
                mSectionTitle.setText(R.string.fxk_section_resources_title);
                mSectionSubtitle.setText(R.string.fxk_section_resources_subtitle);
                populateNames(FxkContent.listResourcePacks());
                break;
            case SECTION_SHADERS:
                mSectionTitle.setText(R.string.fxk_section_shaders_title);
                mSectionSubtitle.setText(R.string.fxk_section_shaders_subtitle);
                populateNames(FxkContent.listShaderPacks());
                break;
            case SECTION_BUILDS:
                mSectionTitle.setText(R.string.fxk_section_builds_title);
                mSectionSubtitle.setText(R.string.fxk_section_builds_subtitle);
                addRow(getString(R.string.fxk_builds_details), true);
                break;
            case SECTION_SKINS:
                mSectionTitle.setText(R.string.fxk_section_skins_title);
                mSectionSubtitle.setText(R.string.fxk_section_skins_subtitle);
                String account = FxkContent.getCurrentAccountName(requireContext());
                File skinsDir = new File(FxkContent.getGameDir(), "CustomSkinLoader");
                addRow(getString(R.string.fxk_skins_details, account, skinsDir.getAbsolutePath()), true);
                break;
            default:
                break;
        }
    }

    private void populateMods() {
        List<FxkContent.ModEntry> entries = FxkContent.getModEntries();
        if (entries.isEmpty()) {
            addRow(getString(R.string.fxk_section_empty), false);
            return;
        }
        for (FxkContent.ModEntry entry : entries) {
            String text = entry.displayName;
            if (!entry.enabled) {
                text += "  ·  " + getString(R.string.fxk_mod_disabled);
            }
            addRow(text, false, entry.enabled);
        }
    }

    private void populateNames(List<String> names) {
        if (names.isEmpty()) {
            addRow(getString(R.string.fxk_section_empty), false);
            return;
        }
        for (String name : names) addRow(name, false);
    }

    private void addRow(String text, boolean multiline) {
        addRow(text, multiline, true);
    }

    private void addRow(String text, boolean multiline, boolean enabled) {
        if (mSectionList == null) return;
        Context context = requireContext();
        TextView row = new TextView(context);
        row.setText(text);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, multiline ? 10f : 10.5f);
        row.setTextColor(ContextCompat.getColor(context,
                enabled ? R.color.fxk_text_primary : R.color.fxk_amber));
        row.setBackgroundResource(R.drawable.fxk_list_item_bg);
        row.setPadding(dp(11), dp(9), dp(11), dp(9));
        row.setLineSpacing(0f, 1.15f);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (!multiline) {
            row.setSingleLine(true);
            row.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(5);
        mSectionList.addView(row, params);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics()));
    }
}
