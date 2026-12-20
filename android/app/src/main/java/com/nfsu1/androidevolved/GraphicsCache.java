package com.nfsu1.androidevolved;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.os.Process;
import java.io.File;
import java.util.List;

/** Only disposable graphics caches in this application's private cache directory. */
final class GraphicsCache {
    // Keep in sync with configurePipelineCache() in main.cpp. Epoch 2 excludes
    // caches from the previous DXVK preparation; those files remain untouched.
    static final String DIRECTORY = "dxvk-v2";

    static void prompt(Activity activity) {
        new AlertDialog.Builder(activity).setTitle("Скинути кеш графіки")
                .setMessage("Поточну сесію гри буде закрито. Шейдери знову скомпілюються під час гри; збереження й налаштування збережуться.")
                .setNegativeButton("Скасувати", null)
                .setPositiveButton("Скинути", (dialog, which) -> reset(activity)).show();
    }

    private static void reset(Activity activity) {
        try {
            ActivityManager manager = (ActivityManager) activity.getSystemService(Activity.ACTIVITY_SERVICE);
            if (manager == null) throw new IllegalStateException("Не вдалося перевірити процес гри.");
            List<ActivityManager.RunningAppProcessInfo> running = manager.getRunningAppProcesses();
            if (running != null) for (ActivityManager.RunningAppProcessInfo process : running)
                if (process.uid == Process.myUid() && process.processName.equals(activity.getPackageName() + ":game"))
                    Process.killProcess(process.pid);
            File cache = new File(activity.getCacheDir(), DIRECTORY);
            if (cache.exists()) {
                File backup = new File(activity.getCacheDir(), DIRECTORY + "-reset-" + System.currentTimeMillis());
                if (!cache.isDirectory() || !cache.renameTo(backup))
                    throw new IllegalStateException("Не вдалося скинути кеш графіки.");
            }
            new AlertDialog.Builder(activity).setTitle("Кеш графіки підготовлено")
                    .setMessage("Наступний запуск створить новий кеш. Попередній збережеться як резервна копія в приватному кеші застосунку.")
                    .setPositiveButton("Гаразд", null).show();
        } catch (RuntimeException error) {
            new AlertDialog.Builder(activity).setTitle("Кеш графіки").setMessage(error.getMessage())
                    .setPositiveButton("Гаразд", null).show();
        }
    }
}
