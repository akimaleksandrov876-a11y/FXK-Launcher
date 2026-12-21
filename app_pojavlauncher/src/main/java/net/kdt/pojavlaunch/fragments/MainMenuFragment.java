package net.kdt.pojavlaunch.fragments;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.fxk.FxkContent;
import net.kdt.pojavlaunch.fxk.FxkDiagnostics;
import net.kdt.pojavlaunch.fxk.FxkLocaleManager;
import net.kdt.pojavlaunch.fxk.FxkModInstaller;
import net.kdt.pojavlaunch.fxk.FxkOptimization;
import net.kdt.pojavlaunch.fxk.FxkSkins;
import net.kdt.pojavlaunch.fxk.FxkThemeManager;
import net.kdt.pojavlaunch.fxk.FxkUpdateChecker;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * PC-style FXK Visuals main menu: sidebar navigation, hero card with RAM control,
 * content sections fed by the real game directory (with Modrinth catalog, skin
 * installer, themes and language switching) and the bottom play bar.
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
    private static final String CATALOG_LOADER = "fabric";

    private final TextView[] mNavViews = new TextView[6];
    private View mRootView;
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
    private TextView mSectionAction;
    private LinearLayout mSectionList;
    private TextView mDevTg;
    private TextView mLangChip;

    private int mCurrentSection = SECTION_HOME;
    private boolean mBindingRam = false;
    private boolean mContentReady = false;

    // Modrinth catalog state
    private boolean mCatalogMode = false;
    private String mCatalogQuery = "";
    private int mCatalogRequestId = 0;
    private FxkModInstaller.ContentKind mCatalogKind = null;
    private TextView mCatalogStatus;
    private EditText mCatalogSearch;

    private boolean mSkinBusy = false;

    private final ActivityResultLauncher<String> mSkinPicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(), this::onSkinPicked);

    public MainMenuFragment() {
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mRootView = view;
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
        mSectionAction = view.findViewById(R.id.fxk_section_action);
        mSectionList = view.findViewById(R.id.fxk_section_list);
        mDevTg = view.findViewById(R.id.fxk_dev_tg);
        mLangChip = view.findViewById(R.id.fxk_lang_chip);

        for (int i = 0; i < mNavViews.length; i++) {
            final int section = i;
            mNavViews[i].setOnClickListener(v -> selectSection(section));
        }

        View openFolder = view.findViewById(R.id.fxk_open_folder);
        openFolder.setOnClickListener(v -> openGameFolder());

        View settingsButton = view.findViewById(R.id.fxk_settings_button);
        settingsButton.setOnClickListener(v -> {
            View topSettings = requireActivity().findViewById(R.id.setting_button);
            if (topSettings != null) topSettings.performClick();
        });

        if (mDevTg != null) {
            mDevTg.setPaintFlags(mDevTg.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
            mDevTg.setOnClickListener(v -> FxkContent.openUrl(requireContext(), "https://t.me/MyLoveWonhee"));
        }
        if (mLangChip != null) {
            mLangChip.setOnClickListener(v -> showLanguageDialog());
        }

        mPlayButton.setOnClickListener(v -> onPlayClicked());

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

        try {
            bindRamValue(LauncherPreferences.PREF_RAM_ALLOCATION);
            refreshHeader();
            refreshVersionCard();
            selectSection(SECTION_HOME);

            mContentReady = FxkContent.isReady();
            applyContentState(mContentReady, FxkContent.getStatus(),
                    FxkContent.getInstalledModsCount(), FxkContent.getTotalModsCount());
            FxkContent.ensureContentAsync(requireContext().getApplicationContext(), this);
        } catch (Throwable throwable) {
            Log.e("MainMenuFragment", "Failed to initialise main menu", throwable);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        try {
            if (mRootView != null) FxkThemeManager.applyToMainMenu(mRootView);
            applyNavStyles();
            refreshHeader();
            refreshVersionCard();
            if (mSectionList != null && mCurrentSection != SECTION_HOME) {
                populateSection(mCurrentSection);
            }
        } catch (Throwable throwable) {
            Log.e("MainMenuFragment", "Failed to refresh main menu", throwable);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        FxkContent.removeListener(this);
        mRootView = null;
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
        mSectionAction = null;
        mSectionList = null;
        mDevTg = null;
        mLangChip = null;
        mCatalogStatus = null;
        mCatalogSearch = null;
        mCatalogKind = null;
        mCatalogRequestId++;
    }

    @Override
    public void onContentState(boolean ready, String status, int installedMods, int totalMods) {
        mContentReady = ready;
        if (mStatus == null) return;
        try {
            applyContentState(ready, status, installedMods, totalMods);
            if (mSectionList != null && mCurrentSection != SECTION_HOME) {
                populateSection(mCurrentSection);
            }
        } catch (Throwable throwable) {
            Log.e("MainMenuFragment", "Failed to apply content state", throwable);
        }
    }

    private void applyContentState(boolean ready, String status, int installedMods, int totalMods) {
        boolean downloading = FxkContent.isDownloadingFxkVisual();
        if (mPlayButton != null) mPlayButton.setEnabled(ready && !downloading);
        if (mStatusDot != null) {
            mStatusDot.setBackgroundResource(ready ? R.drawable.fxk_dot_green : R.drawable.fxk_dot_pending);
        }
        if (mStatus != null && !downloading) {
            if (ready) {
                mStatus.setText(FxkContent.isFxkVisualInstalled()
                        ? R.string.fxk_status_ready : R.string.fxk_status_ready_download);
            } else {
                mStatus.setText(Tools.isValidString(status) ? status : getString(R.string.fxk_status_preparing));
            }
        }
        refreshFooter();
    }

    private void refreshFooter() {
        if (mFooterStats == null) return;
        try {
            int total = FxkContent.getTotalModsCount();
            int installed = Math.min(FxkContent.getInstalledModsCount(), total);
            mFooterStats.setText(getString(R.string.fxk_footer_stats_format,
                    FxkContent.MINECRAFT_VERSION, installed, total, FxkContent.formatBundleSize()));
        } catch (Throwable ignored) {
        }
    }

    private void refreshHeader() {
        if (mGreeting == null) return;
        Context context = requireContext();
        String account = FxkContent.getCurrentAccountName(context);
        MinecraftAccount selected = null;
        try {
            selected = PojavProfile.getCurrentProfileContent(context, null);
            if (selected != null && Tools.isValidString(selected.username)) account = selected.username;
        } catch (Throwable ignored) {
        }
        mGreeting.setText(getString(R.string.fxk_welcome, account));
        try {
            View typeChip = requireActivity().findViewById(R.id.fxk_account_type);
            if (typeChip instanceof TextView) {
                ((TextView) typeChip).setText(selected != null && selected.isMicrosoft
                        ? "Microsoft" : getString(R.string.fxk_account_type_offline));
            }
        } catch (Throwable ignored) {
        }
        if (mLangChip != null) {
            mLangChip.setText(FxkLocaleManager.getDisplayCode(context));
        }
        refreshFooter();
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
        try {
            String profileName = profile != null && Tools.isValidString(profile.name)
                    ? profile.name : getString(R.string.fxk_version_name);
            mVersionName.setText(profileName);
            mVersionMeta.setText(R.string.fxk_version_meta);
            String rendererId;
            try {
                rendererId = FxkOptimization.resolveRenderer(requireContext(), versionId, profile);
            } catch (Throwable throwable) {
                rendererId = "opengles2";
            }
            mVersionRenderer.setText(getString(R.string.fxk_renderer_label,
                    FxkOptimization.getRendererDisplayName(rendererId)));
        } catch (Throwable throwable) {
            Log.e("MainMenuFragment", "Failed to update version card", throwable);
        }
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

    private void showLanguageDialog() {
        Activity activity = getActivity();
        if (activity == null) return;
        new AlertDialog.Builder(activity)
                .setTitle(R.string.fxk_language_dialog_title)
                .setSingleChoiceItems(R.array.fxk_language_entries,
                        FxkLocaleManager.getSelectedIndex(activity), (dialog, which) -> {
                            String tag = FxkLocaleManager.LANGUAGE_TAGS[which];
                            FxkLocaleManager.prefs(activity).edit()
                                    .putString(FxkLocaleManager.PREF_LANGUAGE, tag).apply();
                            dialog.dismiss();
                            activity.recreate();
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void onPlayClicked() {
        if (!mContentReady) {
            Toast.makeText(requireContext(), R.string.fxk_play_preparing, Toast.LENGTH_SHORT).show();
            return;
        }
        if (FxkContent.isFxkVisualInstalled()) {
            ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
            return;
        }
        if (FxkContent.isDownloadingFxkVisual()) {
            Toast.makeText(requireContext(), R.string.fxk_downloading_fxkvisual_start, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!Tools.isNetworkAvailable()) {
            Toast.makeText(requireContext(), R.string.fxk_launching_without_fxkvisual_offline, Toast.LENGTH_LONG).show();
            ExtraCore.setValue(ExtraConstants.LAUNCH_GAME_SKIP_VISUAL, true);
            return;
        }
        Toast.makeText(requireContext(), R.string.fxk_downloading_fxkvisual_start, Toast.LENGTH_SHORT).show();
        if (mPlayButton != null) mPlayButton.setEnabled(false);
        final Context appContext = requireContext().getApplicationContext();
        FxkContent.downloadFxkVisualAsync(appContext, new FxkContent.DownloadListener() {
            @Override
            public void onDownloadProgress(int percent, long downloaded, long total) {
                if (mStatus == null) return;
                if (mStatusDot != null) mStatusDot.setBackgroundResource(R.drawable.fxk_dot_pending);
                mStatus.setText(getString(R.string.fxk_downloading_fxkvisual, percent,
                        FxkContent.formatMegabytes(downloaded), FxkContent.formatMegabytes(total)));
                if (mPlayButton != null) mPlayButton.setEnabled(false);
            }

            @Override
            public void onDownloadFinished(boolean success, String errorMessage) {
                if (!isAdded()) return;
                if (success) {
                    Toast.makeText(requireContext(), R.string.fxk_fxkvisual_installed, Toast.LENGTH_SHORT).show();
                    applyContentState(true, FxkContent.getStatus(),
                            FxkContent.getInstalledModsCount(), FxkContent.getTotalModsCount());
                    if (mCurrentSection == SECTION_MODS && !mCatalogMode) populateMods();
                    ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
                } else {
                    Toast.makeText(requireContext(),
                            getString(R.string.fxk_launching_without_fxkvisual, String.valueOf(errorMessage)),
                            Toast.LENGTH_LONG).show();
                    applyContentState(mContentReady, FxkContent.getStatus(),
                            FxkContent.getInstalledModsCount(), FxkContent.getTotalModsCount());
                    if (mPlayButton != null) mPlayButton.setEnabled(true);
                    // Never block the launch because of FXKVisual: start the game without it.
                    ExtraCore.setValue(ExtraConstants.LAUNCH_GAME_SKIP_VISUAL, true);
                }
            }
        });
    }

    private void applyNavStyles() {
        if (mRootView == null) return;
        Context context = mRootView.getContext();
        for (int i = 0; i < mNavViews.length; i++) {
            if (mNavViews[i] == null) continue;
            boolean active = i == mCurrentSection;
            mNavViews[i].setBackground(active
                    ? FxkThemeManager.createNavActive(context)
                    : ContextCompat.getDrawable(context, R.drawable.fxk_nav_item));
            mNavViews[i].setTextColor(FxkThemeManager.getThemeTextColor(context, !active));
        }
    }

    private void selectSection(int section) {
        mCurrentSection = section;
        mCatalogMode = false;
        mCatalogQuery = "";
        mCatalogKind = null;
        mCatalogStatus = null;
        mCatalogSearch = null;
        mCatalogRequestId++;
        try {
            applyNavStyles();
            configureSectionAction();
            if (mSectionHome == null) return;
            if (section == SECTION_HOME) {
                mSectionHome.setVisibility(View.VISIBLE);
                mSectionContent.setVisibility(View.GONE);
            } else {
                mSectionHome.setVisibility(View.GONE);
                mSectionContent.setVisibility(View.VISIBLE);
                populateSection(section);
            }
        } catch (Throwable throwable) {
            Log.e("MainMenuFragment", "Failed to open section " + section, throwable);
        }
    }

    private boolean isCatalogSection(int section) {
        return section == SECTION_MODS || section == SECTION_RESOURCES
                || section == SECTION_SHADERS || section == SECTION_BUILDS;
    }

    private void configureSectionAction() {
        if (mSectionAction == null) return;
        final int section = mCurrentSection;
        if (isCatalogSection(section)) {
            mSectionAction.setVisibility(View.VISIBLE);
            mSectionAction.setText(mCatalogMode ? R.string.fxk_catalog_local : R.string.fxk_catalog_open_modrinth);
            mSectionAction.setOnClickListener(v -> {
                mCatalogMode = !mCatalogMode;
                mCatalogRequestId++;
                mCatalogQuery = "";
                configureSectionAction();
                populateSection(mCurrentSection);
            });
        } else if (section == SECTION_SKINS) {
            mSectionAction.setVisibility(View.VISIBLE);
            mSectionAction.setText(R.string.fxk_open_game_folder);
            mSectionAction.setOnClickListener(v -> openGameFolder());
        } else {
            mSectionAction.setVisibility(View.GONE);
        }
    }

    private void populateSection(int section) {
        if (mSectionList == null) return;
        mSectionList.removeAllViews();
        mCatalogStatus = null;
        mCatalogSearch = null;
        switch (section) {
            case SECTION_MODS:
                mSectionTitle.setText(R.string.fxk_section_mods_title);
                mSectionSubtitle.setText(mCatalogMode
                        ? R.string.fxk_section_mods_catalog_subtitle
                        : R.string.fxk_section_mods_subtitle);
                if (mCatalogMode) populateModrinth(FxkModInstaller.ContentKind.MOD);
                else populateMods();
                break;
            case SECTION_RESOURCES:
                mSectionTitle.setText(R.string.fxk_section_resources_title);
                mSectionSubtitle.setText(mCatalogMode
                        ? R.string.fxk_section_resources_catalog_subtitle
                        : R.string.fxk_section_resources_subtitle);
                if (mCatalogMode) populateModrinth(FxkModInstaller.ContentKind.RESOURCEPACK);
                else populateNames(FxkContent.listResourcePacks(), "resourcepacks");
                break;
            case SECTION_SHADERS:
                mSectionTitle.setText(R.string.fxk_section_shaders_title);
                mSectionSubtitle.setText(mCatalogMode
                        ? R.string.fxk_section_shaders_catalog_subtitle
                        : R.string.fxk_section_shaders_subtitle);
                if (mCatalogMode) populateModrinth(FxkModInstaller.ContentKind.SHADER);
                else populateNames(FxkContent.listShaderPacks(), "shaderpacks");
                break;
            case SECTION_BUILDS:
                mSectionTitle.setText(R.string.fxk_section_builds_title);
                mSectionSubtitle.setText(mCatalogMode
                        ? R.string.fxk_section_builds_catalog_subtitle
                        : R.string.fxk_section_builds_subtitle);
                if (mCatalogMode) {
                    populateModrinth(FxkModInstaller.ContentKind.MODPACK);
                } else {
                    populateBuilds();
                }
                break;
            case SECTION_SKINS:
                mSectionTitle.setText(R.string.fxk_section_skins_title);
                mSectionSubtitle.setText(R.string.fxk_section_skins_subtitle);
                populateSkins();
                break;
            default:
                break;
        }
    }

    private void populateBuilds() {
        addActionRow(R.string.fxk_check_updates, v -> checkLauncherUpdates());
        if (FxkDiagnostics.getLatestCrashFile(requireContext()) != null) {
            addActionRow(R.string.fxk_crash_log_show, v -> showCrashLog());
        }
        addRow(getString(R.string.fxk_builds_details), true);
        List<String> modpacks = FxkContent.listModpacks();
        if (!modpacks.isEmpty()) {
            addRow(getString(R.string.fxk_builds_downloaded, modpacks.size()), false);
            for (String name : modpacks) {
                TextView row = addRow(name, false);
                makeDeletableRow(row, "modpacks", name);
            }
        }
    }

    private void populateMods() {
        List<FxkContent.ModEntry> entries = FxkContent.getModEntries();
        if (entries.isEmpty()) {
            addRow(getString(R.string.fxk_section_empty), false);
            return;
        }
        if (!FxkContent.isFxkVisualInstalled()) {
            addRow(getString(R.string.fxk_mod_fxkvisual_missing), true);
        }
        Context context = requireContext();
        for (FxkContent.ModEntry entry : entries) {
            String text = entry.displayName;
            if (!entry.enabled) {
                text += "  ·  " + getString(R.string.fxk_mod_disabled);
            }
            TextView row = addRow(text, false, entry.enabled);
            row.setBackground(FxkThemeManager.createRowBackground(context, true, false));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> showModDialog(entry));
        }
    }

    private void showModDialog(FxkContent.ModEntry entry) {
        if (!isAdded()) return;
        Context context = requireContext();
        File gameDir = FxkContent.getGameDir();
        File enabledFile = new File(new File(gameDir, "mods"), entry.fileName);
        File disabledFile = new File(new File(gameDir, "mods-disabled"), entry.fileName + ".disabled");
        File current = enabledFile.isFile() ? enabledFile : disabledFile;
        long size = current.isFile() ? current.length() : 0;
        boolean bundled = FxkContent.isBundledMod(entry.fileName);
        boolean visual = FxkContent.isFxkVisualMod(entry.fileName);
        String kind = visual ? getString(R.string.fxk_mod_kind_visual)
                : bundled ? getString(R.string.fxk_mod_kind_bundled)
                : getString(R.string.fxk_mod_kind_user);
        String message = getString(R.string.fxk_mod_dialog_info,
                entry.fileName, FxkContent.formatMegabytes(size), kind,
                getString(entry.enabled ? R.string.fxk_mod_state_enabled : R.string.fxk_mod_state_disabled));
        AlertDialog.Builder builder = new AlertDialog.Builder(context)
                .setTitle(entry.displayName)
                .setMessage(message)
                .setNegativeButton(android.R.string.cancel, null);
        if (visual) {
            builder.setPositiveButton(R.string.fxk_mod_delete, (d, w) -> confirmDeleteMod(entry));
        } else if (bundled) {
            builder.setPositiveButton(entry.enabled ? R.string.fxk_mod_disable : R.string.fxk_mod_enable,
                    (d, w) -> toggleMod(entry));
        } else {
            builder.setPositiveButton(R.string.fxk_mod_delete, (d, w) -> confirmDeleteMod(entry));
            builder.setNeutralButton(entry.enabled ? R.string.fxk_mod_disable : R.string.fxk_mod_enable,
                    (d, w) -> toggleMod(entry));
        }
        builder.show();
    }

    private void toggleMod(FxkContent.ModEntry entry) {
        if (!isAdded()) return;
        boolean target = !entry.enabled;
        boolean ok = FxkContent.setModEnabled(entry.fileName, target);
        Toast.makeText(requireContext(),
                ok ? getString(target ? R.string.fxk_mod_enabled_toast : R.string.fxk_mod_disabled_toast, entry.displayName)
                        : getString(R.string.fxk_mod_action_error),
                ok ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
        if (ok) {
            if (mCurrentSection == SECTION_MODS) populateSection(SECTION_MODS);
            refreshFooter();
        }
    }

    private void confirmDeleteMod(FxkContent.ModEntry entry) {
        if (!isAdded()) return;
        Context context = requireContext();
        new AlertDialog.Builder(context)
                .setTitle(R.string.fxk_mod_delete_title)
                .setMessage(getString(R.string.fxk_mod_delete_confirm, entry.displayName))
                .setPositiveButton(R.string.fxk_mod_delete, (d, w) -> {
                    boolean ok = FxkContent.deleteMod(entry.fileName);
                    Toast.makeText(context,
                            ok ? getString(R.string.fxk_mod_deleted_toast, entry.displayName)
                                    : getString(R.string.fxk_mod_action_error),
                            ok ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                    if (!isAdded()) return;
                    if (mCurrentSection == SECTION_MODS) populateSection(SECTION_MODS);
                    applyContentState(FxkContent.isReady(), FxkContent.getStatus(),
                            FxkContent.getInstalledModsCount(), FxkContent.getTotalModsCount());
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void populateNames(List<String> names, String folder) {
        if (names.isEmpty()) {
            addRow(getString(R.string.fxk_section_empty), false);
            return;
        }
        for (String name : names) {
            TextView row = addRow(name, false);
            makeDeletableRow(row, folder, name);
        }
    }

    private void makeDeletableRow(TextView row, String folder, String name) {
        if (row == null || folder == null) return;
        Context context = requireContext();
        row.setBackground(FxkThemeManager.createRowBackground(context, true, false));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> confirmDeleteContent(folder, name));
    }

    private void confirmDeleteContent(String folder, String name) {
        if (!isAdded()) return;
        Context context = requireContext();
        new AlertDialog.Builder(context)
                .setTitle(R.string.fxk_content_delete_title)
                .setMessage(getString(R.string.fxk_content_delete_confirm, name))
                .setPositiveButton(R.string.fxk_mod_delete, (d, w) -> {
                    boolean ok = FxkContent.deleteContentEntry(folder, name);
                    Toast.makeText(context,
                            ok ? getString(R.string.fxk_content_deleted_toast, name)
                                    : getString(R.string.fxk_mod_action_error),
                            ok ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                    if (!isAdded()) return;
                    if (mCurrentSection != SECTION_HOME) populateSection(mCurrentSection);
                    refreshFooter();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showCrashLog() {
        if (!isAdded()) return;
        Context context = requireContext();
        File crash = FxkDiagnostics.getLatestCrashFile(context);
        if (crash == null) {
            Toast.makeText(context, R.string.fxk_crash_log_none, Toast.LENGTH_SHORT).show();
            if (mCurrentSection == SECTION_BUILDS) populateSection(SECTION_BUILDS);
            return;
        }
        String preview = FxkDiagnostics.readCrashLog(crash, 6000);
        new AlertDialog.Builder(context)
                .setTitle(R.string.fxk_crash_log_title)
                .setMessage(preview)
                .setPositiveButton(R.string.fxk_crash_log_share, (d, w) -> {
                    String full = FxkDiagnostics.readCrashLog(crash, 200 * 1024);
                    if (!FxkDiagnostics.shareText(context, context.getString(R.string.fxk_crash_log_title), full)) {
                        Toast.makeText(context, R.string.fxk_crash_log_share_error, Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton(R.string.fxk_crash_log_copy, (d, w) -> {
                    String full = FxkDiagnostics.readCrashLog(crash, 200 * 1024);
                    copyToClipboard(context, context.getString(R.string.fxk_crash_log_title), full);
                    Toast.makeText(context, R.string.fxk_crash_log_copied, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.fxk_crash_log_delete, (d, w) -> {
                    boolean deleted = crash.delete();
                    Toast.makeText(context,
                            deleted ? R.string.fxk_crash_log_deleted : R.string.fxk_mod_action_error,
                            Toast.LENGTH_SHORT).show();
                    if (isAdded() && mCurrentSection == SECTION_BUILDS) populateSection(SECTION_BUILDS);
                })
                .show();
    }

    private void checkLauncherUpdates() {
        if (!isAdded()) return;
        Context context = requireContext();
        Toast.makeText(context, R.string.fxk_update_checking, Toast.LENGTH_SHORT).show();
        FxkUpdateChecker.checkAsync((result, error) -> {
            if (!isAdded()) return;
            Context ctx = requireContext();
            if (error != null || result == null) {
                new AlertDialog.Builder(ctx)
                        .setTitle(R.string.fxk_update_title)
                        .setMessage(getString(R.string.fxk_update_error, String.valueOf(error)))
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
                return;
            }
            if (result.hasUpdate()) {
                new AlertDialog.Builder(ctx)
                        .setTitle(R.string.fxk_update_available_title)
                        .setMessage(getString(R.string.fxk_update_available,
                                result.currentBuild, result.latestBuild))
                        .setPositiveButton(R.string.fxk_update_download,
                                (d, w) -> FxkDiagnostics.openUrl(ctx, result.downloadUrl))
                        .setNegativeButton(R.string.fxk_update_later, null)
                        .show();
            } else if (result.latestBuild > 0 && result.currentBuild > 0) {
                new AlertDialog.Builder(ctx)
                        .setTitle(R.string.fxk_update_latest_title)
                        .setMessage(getString(R.string.fxk_update_latest, result.currentBuild))
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            } else {
                String message = result.latestBuild > 0
                        ? getString(R.string.fxk_update_release_build, result.latestBuild, result.versionName)
                        : getString(R.string.fxk_update_release_unknown, result.versionName);
                new AlertDialog.Builder(ctx)
                        .setTitle(R.string.fxk_update_title)
                        .setMessage(message)
                        .setPositiveButton(R.string.fxk_update_download,
                                (d, w) -> FxkDiagnostics.openUrl(ctx, result.downloadUrl))
                        .setNegativeButton(R.string.fxk_update_later, null)
                        .show();
            }
        });
    }

    private void copyToClipboard(Context context, String label, String text) {
        try {
            ClipboardManager manager = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (manager != null) manager.setPrimaryClip(ClipData.newPlainText(label, text));
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Modrinth catalog UI
    // ---------------------------------------------------------------------------------------------

    private void populateModrinth(FxkModInstaller.ContentKind kind) {
        mCatalogKind = kind;
        Context context = requireContext();
        LinearLayout searchRow = new LinearLayout(context);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);

        mCatalogSearch = new EditText(context);
        mCatalogSearch.setHint(R.string.fxk_catalog_search_hint);
        mCatalogSearch.setSingleLine(true);
        mCatalogSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        mCatalogSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        mCatalogSearch.setTextColor(FxkThemeManager.getThemeTextColor(context, false));
        mCatalogSearch.setHintTextColor(FxkThemeManager.getThemeTextColor(context, true));
        mCatalogSearch.setBackgroundResource(R.drawable.fxk_list_item_bg);
        mCatalogSearch.setPadding(dp(10), dp(6), dp(10), dp(6));
        mCatalogSearch.setText(mCatalogQuery);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        searchRow.addView(mCatalogSearch, inputParams);

        TextView searchButton = new TextView(context);
        searchButton.setText(R.string.fxk_catalog_search);
        searchButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        searchButton.setTypeface(Typeface.DEFAULT_BOLD);
        searchButton.setGravity(Gravity.CENTER);
        searchButton.setTextColor(FxkThemeManager.getThemeTextColor(context, false));
        searchButton.setBackground(FxkThemeManager.createRowBackground(context, true, true));
        searchButton.setPadding(dp(10), 0, dp(10), 0);
        searchButton.setClickable(true);
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        buttonParams.leftMargin = dp(6);
        searchRow.addView(searchButton, buttonParams);
        searchButton.setOnClickListener(v -> {
            if (mCatalogSearch != null) {
                mCatalogQuery = mCatalogSearch.getText().toString().trim();
                loadCatalog();
            }
        });
        mCatalogSearch.setOnEditorActionListener((v, actionId, event) -> {
            mCatalogQuery = mCatalogSearch.getText().toString().trim();
            loadCatalog();
            return true;
        });
        addViewToSection(searchRow, bottomMarginParams(6));

        mCatalogStatus = new TextView(context);
        mCatalogStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        mCatalogStatus.setTextColor(FxkThemeManager.getThemeTextColor(context, true));
        mCatalogStatus.setPadding(dp(2), dp(4), dp(2), dp(6));
        addViewToSection(mCatalogStatus, bottomMarginParams(2));

        loadCatalog();
    }

    private void loadCatalog() {
        if (mCatalogKind == null || mCatalogStatus == null || mSectionList == null) return;
        final int requestId = ++mCatalogRequestId;
        final FxkModInstaller.ContentKind kind = mCatalogKind;
        final String loader = CATALOG_LOADER;
        final String mcVersion = FxkContent.MINECRAFT_VERSION;
        removeViewsAfter(mCatalogStatus);
        mCatalogStatus.setVisibility(View.VISIBLE);
        mCatalogStatus.setText(R.string.fxk_catalog_loading);
        FxkModInstaller.searchAsync(mCatalogQuery, kind, loader, mcVersion, 20, 0,
                (results, error) -> {
                    if (!isAdded() || requestId != mCatalogRequestId || kind != mCatalogKind) return;
                    if (mCatalogStatus == null) return;
                    if (error != null) {
                        mCatalogStatus.setText(getString(R.string.fxk_catalog_error, error));
                        return;
                    }
                    if (results == null || results.isEmpty()) {
                        mCatalogStatus.setText(R.string.fxk_catalog_empty);
                        return;
                    }
                    mCatalogStatus.setVisibility(View.GONE);
                    for (FxkModInstaller.ProjectInfo project : results) {
                        addProjectRow(kind, project);
                    }
                });
    }

    private void addProjectRow(FxkModInstaller.ContentKind kind, FxkModInstaller.ProjectInfo project) {
        Context context = requireContext();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(11), dp(8), dp(11), dp(8));
        card.setBackground(FxkThemeManager.createRowBackground(context, true, false));
        card.setClickable(true);
        card.setFocusable(true);

        TextView title = new TextView(context);
        title.setText(project.title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(FxkThemeManager.getThemeTextColor(context, false));
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(title);

        TextView description = new TextView(context);
        description.setText(project.description);
        description.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.8f);
        description.setTextColor(FxkThemeManager.getThemeTextColor(context, true));
        description.setMaxLines(2);
        description.setEllipsize(TextUtils.TruncateAt.END);
        description.setLineSpacing(0f, 1.1f);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(1);
        card.addView(description, descParams);

        TextView meta = new TextView(context);
        String author = project.author == null ? "" : project.author;
        meta.setText("↓ " + formatDownloads(project.downloads) + " · " + author);
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f);
        meta.setTypeface(Typeface.DEFAULT_BOLD);
        meta.setTextColor(FxkThemeManager.getTheme(context).accentSoft);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = dp(2);
        card.addView(meta, metaParams);

        card.setOnClickListener(v -> openVersionsDialog(kind, project));
        addViewToSection(card, bottomMarginParams(5));
    }

    private void openVersionsDialog(FxkModInstaller.ContentKind kind, FxkModInstaller.ProjectInfo project) {
        if (!isAdded() || mCatalogKind != kind) return;
        Context context = requireContext();
        final AlertDialog loadingDialog = new AlertDialog.Builder(context)
                .setTitle(project.title)
                .setMessage(R.string.fxk_catalog_versions_loading)
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        final String loader = CATALOG_LOADER;
        final String mcVersion = FxkContent.MINECRAFT_VERSION;
        FxkModInstaller.listVersionsAsync(project.id, kind, loader, mcVersion,
                (versions, error) -> {
                    try {
                        loadingDialog.dismiss();
                    } catch (Throwable ignored) {
                    }
                    if (!isAdded() || mCatalogKind != kind) return;
                    if (error != null) {
                        Toast.makeText(requireContext(), getString(R.string.fxk_catalog_error, error),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (versions == null || versions.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.fxk_catalog_no_versions,
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    int count = Math.min(versions.size(), 40);
                    final String[] labels = new String[count];
                    for (int i = 0; i < count; i++) {
                        FxkModInstaller.VersionInfo version = versions.get(i);
                        StringBuilder label = new StringBuilder(version.displayName());
                        if (kind != FxkModInstaller.ContentKind.MOD) {
                            if (version.gameVersions.contains(mcVersion)) {
                                label.append(" · ").append(mcVersion).append(" ✓");
                            } else if (!version.gameVersions.isEmpty()) {
                                label.append(" · ").append(version.gameVersions.get(0));
                            }
                        }
                        if (version.size > 0) {
                            label.append(" · ").append(FxkContent.formatMegabytes(version.size));
                        }
                        labels[i] = label.toString();
                    }
                    new AlertDialog.Builder(requireContext())
                            .setTitle(project.title)
                            .setItems(labels, (dialog, which) -> installSelectedVersion(kind, project, versions.get(which)))
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                });
    }

    private void installSelectedVersion(FxkModInstaller.ContentKind kind, FxkModInstaller.ProjectInfo project,
                                        FxkModInstaller.VersionInfo version) {
        if (!isAdded()) return;
        Context context = requireContext();
        if (mCatalogStatus != null) {
            mCatalogStatus.setVisibility(View.VISIBLE);
            mCatalogStatus.setText(getString(R.string.fxk_catalog_installing, project.title));
        }
        Toast.makeText(context, getString(R.string.fxk_catalog_installing, project.title), Toast.LENGTH_SHORT).show();
        FxkModInstaller.installVersionAsync(context.getApplicationContext(), version, kind,
                CATALOG_LOADER, FxkContent.MINECRAFT_VERSION, (message, success) -> {
                    if (!isAdded()) return;
                    Toast.makeText(requireContext(), message, success ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                    if (mCatalogStatus != null) {
                        mCatalogStatus.setVisibility(View.VISIBLE);
                        mCatalogStatus.setText(message);
                    }
                    refreshFooter();
                    if (success && mCurrentSection != SECTION_HOME && !mCatalogMode) {
                        populateSection(mCurrentSection);
                    }
                });
    }

    private void removeViewsAfter(View anchor) {
        if (mSectionList == null || anchor == null) return;
        int index = mSectionList.indexOfChild(anchor);
        if (index < 0) return;
        int childCount = mSectionList.getChildCount();
        if (childCount > index + 1) {
            mSectionList.removeViews(index + 1, childCount - index - 1);
        }
    }

    private static String formatDownloads(long downloads) {
        if (downloads >= 1000000L) return String.format(Locale.ROOT, "%.1fM", downloads / 1000000f);
        if (downloads >= 1000L) return String.format(Locale.ROOT, "%.1fK", downloads / 1000f);
        return String.valueOf(downloads);
    }

    // ---------------------------------------------------------------------------------------------
    // Skins UI
    // ---------------------------------------------------------------------------------------------

    private void populateSkins() {
        Context context = requireContext();
        String username = FxkSkins.getCurrentUsername(context);
        File skinFile = FxkSkins.getSkinFile(context);
        boolean hasSkin = skinFile.isFile() && skinFile.length() > 0;

        addRow(getString(R.string.fxk_skins_account, username), false);
        if (hasSkin) {
            addRow(getString(R.string.fxk_skins_current_local, skinFile.getName(),
                    FxkContent.formatMegabytes(skinFile.length())), true);
        } else {
            addRow(getString(R.string.fxk_skins_none), true);
        }
        addRow(getString(R.string.fxk_skins_folder, FxkSkins.getSkinsDir().getAbsolutePath()), true);

        addActionRow(R.string.fxk_skins_pick_png, v -> {
            if (mSkinBusy) return;
            try {
                mSkinPicker.launch("image/*");
            } catch (Throwable throwable) {
                Toast.makeText(requireContext(), getString(R.string.fxk_skins_error,
                        String.valueOf(throwable.getMessage())), Toast.LENGTH_LONG).show();
            }
        });
        addActionRow(R.string.fxk_skins_elyby, v -> showElyByDialog());
        if (hasSkin) {
            addActionRow(R.string.fxk_skins_remove, v -> {
                if (FxkSkins.deleteLocalSkin(requireContext())) {
                    Toast.makeText(requireContext(), R.string.fxk_skins_removed, Toast.LENGTH_SHORT).show();
                    populateSection(SECTION_SKINS);
                    refreshFooter();
                }
            });
        }
    }

    private void onSkinPicked(Uri uri) {
        if (uri == null || mSkinBusy || !isAdded()) return;
        mSkinBusy = true;
        Context context = requireContext();
        Toast.makeText(context, R.string.fxk_skins_installing_png, Toast.LENGTH_SHORT).show();
        FxkSkins.installFromPngAsync(context.getApplicationContext(), uri, (message, success) -> {
            mSkinBusy = false;
            if (!isAdded()) return;
            Toast.makeText(requireContext(), message, success ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
            if (mCurrentSection == SECTION_SKINS) populateSection(SECTION_SKINS);
            refreshFooter();
        });
    }

    private void showElyByDialog() {
        if (!isAdded()) return;
        Context context = requireContext();
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setHint(R.string.fxk_skins_elyby_hint);
        input.setText(FxkSkins.getCurrentUsername(context));
        input.setSelection(input.getText().length());
        FrameLayout container = new FrameLayout(context);
        int padding = dp(18);
        container.setPadding(padding, dp(8), padding, 0);
        container.addView(input);
        new AlertDialog.Builder(context)
                .setTitle(R.string.fxk_skins_elyby_title)
                .setView(container)
                .setPositiveButton(R.string.fxk_skins_install,
                        (dialog, which) -> installElyBy(input.getText().toString()))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void installElyBy(String nickname) {
        if (!isAdded() || mSkinBusy) return;
        if (nickname == null || nickname.trim().isEmpty()) {
            Toast.makeText(requireContext(), R.string.fxk_skins_elyby_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        mSkinBusy = true;
        Context context = requireContext();
        Toast.makeText(context, R.string.fxk_skins_installing_elyby, Toast.LENGTH_SHORT).show();
        FxkSkins.installFromElyByAsync(context.getApplicationContext(), nickname, (message, success) -> {
            mSkinBusy = false;
            if (!isAdded()) return;
            Toast.makeText(requireContext(), message, success ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
            if (mCurrentSection == SECTION_SKINS) populateSection(SECTION_SKINS);
            refreshFooter();
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Row helpers
    // ---------------------------------------------------------------------------------------------

    private void addActionRow(int textRes, View.OnClickListener listener) {
        if (mSectionList == null) return;
        Context context = requireContext();
        TextView row = new TextView(context);
        row.setText(textRes);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        row.setTypeface(Typeface.DEFAULT_BOLD);
        row.setTextColor(FxkThemeManager.getThemeTextColor(context, false));
        row.setBackground(FxkThemeManager.createRowBackground(context, true, true));
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(listener);
        addViewToSection(row, bottomMarginParams(6));
    }

    private TextView addRow(String text, boolean multiline) {
        return addRow(text, multiline, true);
    }

    private TextView addRow(String text, boolean multiline, boolean enabled) {
        if (mSectionList == null) return null;
        Context context = requireContext();
        TextView row = new TextView(context);
        row.setText(text);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, multiline ? 10f : 10.5f);
        row.setTextColor(enabled ? FxkThemeManager.getThemeTextColor(context, false)
                : ContextCompat.getColor(context, R.color.fxk_amber));
        row.setBackground(FxkThemeManager.createRowBackground(context, false, false));
        row.setPadding(dp(11), dp(9), dp(11), dp(9));
        row.setLineSpacing(0f, 1.15f);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (!multiline) {
            row.setSingleLine(true);
            row.setEllipsize(TextUtils.TruncateAt.END);
        }
        addViewToSection(row, bottomMarginParams(5));
        return row;
    }

    private void addViewToSection(View view, LinearLayout.LayoutParams params) {
        if (mSectionList == null) return;
        mSectionList.addView(view, params);
    }

    private LinearLayout.LayoutParams bottomMarginParams(int marginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(marginDp);
        return params;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics()));
    }
}
