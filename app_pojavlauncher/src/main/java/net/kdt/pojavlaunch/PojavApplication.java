package net.kdt.pojavlaunch;

import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.*;
import android.os.*;
import androidx.core.app.*;

import android.util.*;
import java.io.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import net.kdt.pojavlaunch.lifecycle.ContextExecutor;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.tasks.AsyncAssetManager;
import net.kdt.pojavlaunch.utils.*;
import net.kdt.pojavlaunch.utils.FileUtils;

public class PojavApplication extends Application {
	public static final String CRASH_REPORT_TAG = "PojavCrashReport";
	public static final ExecutorService sExecutorService = new ThreadPoolExecutor(4, 4, 500, TimeUnit.MILLISECONDS,  new LinkedBlockingQueue<>());
	public static Context sAppContext;
	
	@Override
	public void onCreate() {
		sAppContext = getApplicationContext();
		ContextExecutor.setApplication(this);
		Thread.setDefaultUncaughtExceptionHandler((thread, th) -> {
			try {
				String crashDir = Tools.DIR_DATA != null ? Tools.DIR_DATA : getFilesDir().getAbsolutePath();
				boolean storagePermAllowed = (Build.VERSION.SDK_INT < 23 || Build.VERSION.SDK_INT >= 29 ||
						ActivityCompat.checkSelfPermission(PojavApplication.this, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) && Tools.checkStorageRoot(PojavApplication.this);
				File crashFile = new File(storagePermAllowed && Tools.DIR_GAME_HOME != null ? Tools.DIR_GAME_HOME : crashDir, "latestcrash.txt");
				String report = "FXK Launcher crash report\n"
						+ " - Time: " + DateFormat.getDateTimeInstance().format(new Date()) + "\n"
						+ " - Device: " + Build.PRODUCT + " " + Build.MODEL + "\n"
						+ " - Android version: " + Build.VERSION.RELEASE + "\n"
						+ " - Launcher version: " + BuildConfig.VERSION_NAME + "\n"
						+ " - Thread: " + (thread != null ? thread.getName() : "unknown") + "\n"
						+ " - Crash stack trace:\n"
						+ Log.getStackTraceString(th);
				Log.e(CRASH_REPORT_TAG, report);
				// Write the report to both the external and internal files dir so it survives
				// even if storage is unavailable or the process is killed early.
				for (String dir : new String[]{crashDir, crashFile.getParent()}) {
					if (dir == null) continue;
					try {
						File f = new File(dir, "latestcrash.txt");
						FileUtils.ensureParentDirectory(f);
						try (OutputStream out = new FileOutputStream(f)) {
							out.write(report.getBytes("UTF-8"));
							out.flush();
						}
					} catch (Throwable throwable) {
						Log.e(CRASH_REPORT_TAG, " - Exception attempt saving crash stack trace:", throwable);
					}
				}
				FatalErrorActivity.showError(PojavApplication.this, crashFile.getAbsolutePath(), storagePermAllowed, th);
			} catch (Throwable throwable) {
				Log.e(CRASH_REPORT_TAG, " - Crash handler failed:", throwable);
			}
			// Give the error activity a moment to appear and the report to be flushed.
			try {
				new Handler(Looper.getMainLooper()).postDelayed(Tools::fullyExit, 1500);
			} catch (Throwable ignored) {
				Tools.fullyExit();
			}
		});
		
		try {
			super.onCreate();
			try {
				if (LauncherPreferences.DEFAULT_PREF == null) {
					LauncherPreferences.DEFAULT_PREF = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
					LauncherPreferences.PREF_FORCE_ENGLISH = LauncherPreferences.DEFAULT_PREF.getBoolean("force_english", false);
				}
				if(Tools.checkStorageRoot(this)){
					// Implicitly initializes early constants and storage constants.
					// Required to run the main activity properly.
					LauncherPreferences.loadPreferences(this);
				} else {
					// In other cases, only initialize enough for the basicmost basics to work
					// and not explode.
					Tools.initEarlyConstants(this);
				}
			} catch (Throwable throwable) {
				Log.e(CRASH_REPORT_TAG, "Failed to load preferences, continuing with defaults", throwable);
				if (Tools.DIR_DATA == null) {
					try {
						Tools.initStorageConstants(this);
					} catch (Throwable ignored) {
					}
				}
			}
			Tools.DEVICE_ARCHITECTURE = Architecture.getDeviceArchitecture();
			//Force x86 lib directory for Asus x86 based zenfones
			if(Architecture.isx86Device() && Architecture.is32BitsDevice()){
				String originalJNIDirectory = getApplicationInfo().nativeLibraryDir;
				getApplicationInfo().nativeLibraryDir = originalJNIDirectory.substring(0,
												originalJNIDirectory.lastIndexOf("/"))
												.concat("/x86");
			}
			AsyncAssetManager.unpackRuntime(getAssets());
		} catch (Throwable throwable) {
			Log.e(CRASH_REPORT_TAG, "Application startup failed", throwable);
			Intent ferrorIntent = new Intent(this, FatalErrorActivity.class);
			ferrorIntent.putExtra("throwable", throwable);
			ferrorIntent.setFlags(FLAG_ACTIVITY_NEW_TASK);
			startActivity(ferrorIntent);
		}
	}

	@Override
	public void onTerminate() {
		super.onTerminate();
		ContextExecutor.clearApplication();
	}

	@Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleUtils.setLocale(base));
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        LocaleUtils.setLocale(this);
    }
}
