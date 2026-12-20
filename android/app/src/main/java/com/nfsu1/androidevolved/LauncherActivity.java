package com.nfsu1.androidevolved;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Launcher in the style of the MW and Carbon ports: game files and JUGAR on the left, options on the
 * right (Vulkan driver, resolution, frame cap, widescreen, compatibility).
 */
public final class LauncherActivity extends Activity {
    private static final int REQUEST_DRIVER_ZIP = 45, REQUEST_DRIVER_PROBE = 46;
    // Launcher accent: Underground orange/red (the NFSU2 port is green).
    private static final int ACCENT = 0xFFFF7A1A;
    /** {label, guest language name, LANGUAGES/<file>.bin}. */
    private static final String[][] LANGUAGES = {
        {"Español", "Spanish", "Spanish"}, {"English", "English", "English"},
        {"Français", "French", "French"}, {"Deutsch", "German", "German"},
        {"Italiano", "Italian", "Italian"}, {"Nederlands", "Dutch", "Dutch"},
        {"Svenska", "Swedish", "Swedish"}, {"한국어", "Korean", "Korean"},
        {"中文", "Chinese", "Chinese"}
    };

    private LinearLayout checksList, optionsList;
    private TextView status;
    private Button play, access;
    private boolean playAfterProbe, checkingUpdates, resumed;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        setContentView(buildScreen());
        checkUpdates(false);
        String updated = ReleaseUpdates.pendingWhatsNew(this);
        if (updated != null) showWhatsNew(updated);
    }

    /** First launch after an update: the installed version's release notes from GitHub. */
    private void showWhatsNew(String version) {
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Оновлено до версії " + version + "!")
                .setMessage("Завантаження списку змін…")
                .setPositiveButton("Гаразд", (d, which) -> ReleaseUpdates.whatsNewSeen(this))
                .setNeutralButton("Переглянути на GitHub", (d, which) -> {
                    ReleaseUpdates.whatsNewSeen(this);
                    openUrl(Uri.parse("https://github.com/codepdbh/nfsu1-recompiled/releases/tag/v" + Uri.encode(version)));
                })
                .setOnCancelListener(d -> ReleaseUpdates.whatsNewSeen(this))
                .show();
        ReleaseUpdates.releaseNotes(this, version, notes -> {
            if (!dialog.isShowing()) return;
            // In the app, skip the download/install preamble of the release page.
            int start = notes == null ? -1 : notes.indexOf("Novedades");
            if (start > 0) notes = notes.substring(start);
            dialog.setMessage(notes != null ? notes
                    : "Не вдалося завантажити список змін (немає з’єднання або ще не опубліковано). Можна переглянути на GitHub.");
        });
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        refresh();
        String crash = Diagnostics.unreportedCrash(this);
        if (crash != null) {
            Diagnostics.acknowledgeCrashes(this);
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Гра аварійно завершилася").setMessage(crash + ".\n\nНадіслати повний журнал на GitHub, щоб помилку виправили?")
                    .setPositiveButton("Повідомити на GitHub", (dialog, which) -> prepareReport(crash))
                    .setNegativeButton("Не зараз", null).show();
        }
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    // ---- Screen ------------------------------------------------------------------------------------------

    private View buildScreen() {
        FrameLayout screen = new FrameLayout(this);
        screen.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xFF0E0604, 0xFF2E0B05, 0xFF0E0604}));
        LinearLayout columns = new LinearLayout(this);
        columns.setPadding(dp(24), dp(10), dp(24), dp(10));
        screen.addView(columns, new FrameLayout.LayoutParams(-1, -1));

        // Left: logo, game files and JUGAR.
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        ScrollView leftScroll = new ScrollView(this);
        leftScroll.setFillViewport(true);
        leftScroll.addView(left);
        columns.addView(leftScroll, new LinearLayout.LayoutParams(0, -1, 1.1f));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.icono);
        logo.setAdjustViewBounds(true);
        header.addView(logo, new LinearLayout.LayoutParams(dp(76), dp(76)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(14), 0, 0, 0);
        titles.addView(label("Need for Speed Underground", 18, Color.WHITE, true));
        titles.addView(label("PC · нативно перекомпільовано для Android", 12, 0x99FFFFFF, false));
        header.addView(titles);
        left.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout card = card();
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.topMargin = dp(8);
        left.addView(card, cardParams);
        card.addView(label("ФАЙЛИ ГРИ", 12, ACCENT, true));
        status = label("", 13, 0xDDFFFFFF, false);
        status.setPadding(0, dp(4), 0, dp(6));
        card.addView(status);
        checksList = new LinearLayout(this);
        checksList.setOrientation(LinearLayout.VERTICAL);
        card.addView(checksList);

        play = actionButton("ГРАТИ", true);
        play.setOnClickListener(view -> play());
        LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(-1, dp(54));
        playParams.topMargin = dp(8);
        left.addView(play, playParams);

        access = actionButton("Дозволити доступ до внутрішньої пам’яті/nfsu1", false);
        access.setOnClickListener(view -> requestAccess());
        LinearLayout.LayoutParams accessParams = new LinearLayout.LayoutParams(-1, dp(46));
        accessParams.topMargin = dp(10);
        left.addView(access, accessParams);

        Button channel = actionButton("Офіційний канал розробника", false);
        channel.setOnClickListener(view -> openChannel());
        LinearLayout.LayoutParams channelParams = new LinearLayout.LayoutParams(-1, dp(46));
        channelParams.topMargin = dp(10);
        left.addView(channel, channelParams);

        // Right: options.
        LinearLayout right = card();
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(0, -1, 1f);
        rightParams.leftMargin = dp(24);
        columns.addView(right, rightParams);
        right.addView(label("ПАРАМЕТРИ", 12, ACCENT, true));
        TextView note = label("Застосовуються після натискання ГРАТИ.", 12, 0x88FFFFFF, false);
        note.setPadding(0, dp(2), 0, dp(4));
        right.addView(note);
        ScrollView scroll = new ScrollView(this);
        optionsList = new LinearLayout(this);
        optionsList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(optionsList);
        right.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        return screen;
    }

    private void refresh() {
        boolean allowed = allowed();
        File root = gameRoot();
        checksList.removeAllViews();
        boolean exe = allowed && new File(root, "Speed.exe").isFile();
        addCheck("Speed.exe", exe, true);
        StringBuilder missing = new StringBuilder();
        for (String folder : new String[] {"GLOBAL", "TRACKS", "CARS", "FRONTEND", "LANGUAGES"})
            if (!(allowed && new File(root, folder).isDirectory())) missing.append(missing.length() == 0 ? "" : ", ").append(folder);
        addCheck(missing.length() == 0 ? "Папки гри" : "Відсутні папки: " + missing, missing.length() == 0, true);
        // Without it the game has no text: JUGAR stays off, so say which file is missing.
        boolean language = allowed && !languages().isEmpty();
        if (exe && !language) addCheck("Відсутній LANGUAGES/<мова>.bin", false, true);
        boolean ready = exe && language;
        status.setText(!allowed ? "Дозвольте доступ до файлів, щоб читати внутрішню пам’ять/nfsu1."
                : ready ? "Внутрішня пам’ять/nfsu1" : "Скопіюйте файли гри у внутрішню пам’ять/nfsu1.");
        if (ready) {
            // The mods folder (GameMods): created with its instructions, its mods listed here.
            GameMods.prepare();
            List<String> mods = GameMods.names();
            if (!mods.isEmpty()) addCheck(GameOptions.get(this, GameOptions.MODS).equals("on")
                    ? String.format("Моди: %s", String.join(", ", mods)) : String.format("Моди вимкнено в параметрах (%d у папці)", mods.size()), true, true);
        }
        play.setEnabled(ready);
        play.setAlpha(ready ? 1f : .45f);
        access.setVisibility(allowed ? View.GONE : View.VISIBLE);
        refreshOptions();
    }

    private void refreshOptions() {
        optionsList.removeAllViews();
        GpuDrivers.Driver driver = GpuDrivers.selected(this);
        // Custom drivers (libadrenotools) exist only in the 64-bit build.
        if (android.os.Process.is64Bit())
            optionsList.addView(optionRow("Драйвер Vulkan", driver == null ? "Системний" : driver.name, this::chooseDriver));
        optionsList.addView(optionRow("Перевірити драйвер", "GPU і функції Vulkan", () -> probeDriver(false)));
        optionsList.addView(optionRow("Мова", languageLabel(), this::chooseLanguage));
        optionsList.addView(optionRow("Скинути кеш графіки", "Перегенерувати шейдери", () -> GraphicsCache.prompt(this)));
        for (GameOptions.Option option : GameOptions.ALL)
            optionsList.addView(optionRow(option.title, option.label(GameOptions.get(this, option.key)), () -> chooseOption(option)));
        optionsList.addView(optionRow("Мапінг геймпада",
                GameOptions.defaultGamepadMap(this) ? "Стандартний" : "Змінений", this::chooseGamepadMap));
        optionsList.addView(optionRow("Онлайн-сервер", GameOptions.onlineServer(this), this::chooseOnlineServer));
        optionsList.addView(optionRow("Перевірити оновлення",
                checkingUpdates ? "Перевірка GitHub…" : "Версія " + ReleaseUpdates.installed(this), () -> checkUpdates(true)));
        optionsList.addView(optionRow("Повідомити про проблему", "Повний журнал на GitHub", () -> prepareReport(null)));
    }

    // ---- Options ---------------------------------------------------------------------------------------

    private List<String[]> languages() {
        List<String[]> found = new ArrayList<>();
        File root = gameRoot();
        for (String[] language : LANGUAGES)
            if (new File(root, "LANGUAGES/" + language[2] + ".bin").isFile()) found.add(language);
        return found;
    }

    private String languageLabel() {
        String current = GameOptions.language(this);
        for (String[] language : LANGUAGES) if (language[1].equals(current)) return language[0];
        return current;
    }

    private void chooseLanguage() {
        List<String[]> found = allowed() ? languages() : new ArrayList<>();
        if (found.isEmpty()) { message("Мова", "Не знайдено мов у внутрішній пам’яті/nfsu1/LANGUAGES."); return; }
        String[] names = new String[found.size()];
        int checked = 0;
        for (int i = 0; i < names.length; i++) {
            names[i] = found.get(i)[0];
            if (found.get(i)[1].equals(GameOptions.language(this))) checked = i;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Мова")
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    GameOptions.prefs(this).edit().putString(GameOptions.LANGUAGE, found.get(which)[1]).apply();
                    dialog.dismiss(); refreshOptions();
                }).setNegativeButton("Скасувати", null).show();
    }

    private void chooseOption(GameOptions.Option option) {
        String current = GameOptions.get(this, option.key);
        int checked = 0;
        for (int i = 0; i < option.values.length; i++) if (option.values[i].equals(current)) checked = i;
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(option.title)
                .setSingleChoiceItems(option.labels, checked, (dialog, which) -> {
                    GameOptions.set(this, option.key, option.values[which]);
                    dialog.dismiss(); refreshOptions();
                }).setNegativeButton("Скасувати", null).show();
    }

    private void chooseGamepadMap() {
        int[] map = GameOptions.gamepadMap(this);
        String[] items = new String[GameOptions.GAMEPAD_ACTION_TITLES.length];
        for (int i = 0; i < items.length; i++)
            items[i] = GameOptions.GAMEPAD_ACTION_TITLES[i] + ": " + GameOptions.GAMEPAD_BUTTON_NAMES[map[i]];
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setCustomTitle(gamepadMapTitle())
                .setItems(items, (dialog, which) -> chooseGamepadButton(which))
                .setNeutralButton("Скинути", (dialog, which) -> {
                    GameOptions.resetGamepadMap(this);
                    reopenGamepadMap();
                })
                .setNegativeButton("Закрити", null)
                .show();
    }

    private android.view.View gamepadMapTitle() {
        float density = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding = Math.round(22 * density);
        box.setPadding(padding, padding, padding, 0);
        android.widget.TextView title = new android.widget.TextView(this);
        title.setText("Мапінг геймпада");
        title.setTextSize(20);
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        android.widget.TextView note = new android.widget.TextView(this);
        note.setText("Режим «Як клавіатура». RT — газ, LT — гальмо; стік і D-pad — керування.");
        note.setTextSize(13);
        note.setTextColor(0xCCFFFFFF);
        note.setPadding(0, Math.round(4 * density), 0, 0);
        box.addView(title);
        box.addView(note);
        return box;
    }

    private void chooseGamepadButton(int action) {
        int current = GameOptions.gamepadMap(this)[action];
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(GameOptions.GAMEPAD_ACTION_TITLES[action] + ": " + GameOptions.GAMEPAD_BUTTON_NAMES[current])
                .setMessage("Натисніть кнопку на геймпаді, щоб призначити її.")
                .setNegativeButton("Скасувати", (d, which) -> reopenGamepadMap())
                .setOnCancelListener(d -> reopenGamepadMap())
                .create();
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (event.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
            int button = gamepadButtonFor(event);
            if (button < 0) return false;
            if (event.getRepeatCount() > 0) return true;
            GameOptions.setGamepadButton(this, action, button);
            d.dismiss();
            reopenGamepadMap();
            return true;
        });
        dialog.show();
    }

    /** Gamepad button index for a captured key event (native GamepadInput::Button order). */
    private static int gamepadButtonFor(android.view.KeyEvent event) {
        switch (event.getKeyCode()) {
            case android.view.KeyEvent.KEYCODE_BUTTON_A: case android.view.KeyEvent.KEYCODE_BUTTON_1: return 0;
            case android.view.KeyEvent.KEYCODE_BUTTON_B: case android.view.KeyEvent.KEYCODE_BUTTON_2: return 1;
            case android.view.KeyEvent.KEYCODE_BUTTON_X: case android.view.KeyEvent.KEYCODE_BUTTON_3: return 2;
            case android.view.KeyEvent.KEYCODE_BUTTON_Y: case android.view.KeyEvent.KEYCODE_BUTTON_4: return 3;
            case android.view.KeyEvent.KEYCODE_BUTTON_L1: case android.view.KeyEvent.KEYCODE_BUTTON_5: return 4;
            case android.view.KeyEvent.KEYCODE_BUTTON_R1: case android.view.KeyEvent.KEYCODE_BUTTON_6: return 5;
            case android.view.KeyEvent.KEYCODE_BUTTON_L2: case android.view.KeyEvent.KEYCODE_BUTTON_7: return 6;
            case android.view.KeyEvent.KEYCODE_BUTTON_R2: case android.view.KeyEvent.KEYCODE_BUTTON_8: return 7;
            case android.view.KeyEvent.KEYCODE_BUTTON_START: case android.view.KeyEvent.KEYCODE_BUTTON_10: return 8;
            case android.view.KeyEvent.KEYCODE_BUTTON_SELECT: case android.view.KeyEvent.KEYCODE_BUTTON_9: return 9;
            case android.view.KeyEvent.KEYCODE_BUTTON_THUMBL: case android.view.KeyEvent.KEYCODE_BUTTON_11: return 10;
            case android.view.KeyEvent.KEYCODE_BUTTON_THUMBR: case android.view.KeyEvent.KEYCODE_BUTTON_12: return 11;
            case android.view.KeyEvent.KEYCODE_BACK: {
                int source = event.getSource();
                boolean pad = (source & android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD
                        || (source & android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK;
                return pad ? 9 : -1;
            }
            default: return -1;
        }
    }

    private void reopenGamepadMap() {
        main.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            refreshOptions();
            chooseGamepadMap();
        });
    }

    private void chooseOnlineServer() {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setSingleLine(true);
        input.setText(GameOptions.onlineServer(this));
        input.setSelection(input.getText().length());
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Онлайн-сервер")
                .setMessage("Онлайн-режим гри (EA Nation) підключається до цього сервера спільноти замість серверів EA, які вже закриті.")
                .setView(box)
                .setPositiveButton("Зберегти", (dialog, which) -> {
                    String value = input.getText().toString().trim();
                    if (!GameOptions.validServer(value)) { message("Онлайн-сервер", "\"" + value + "\" — недійсне ім’я сервера."); return; }
                    GameOptions.prefs(this).edit().putString(GameOptions.ONLINE_SERVER, value).apply();
                    refreshOptions();
                })
                .setNeutralButton("Відновити", (dialog, which) -> {
                    GameOptions.prefs(this).edit().remove(GameOptions.ONLINE_SERVER).apply();
                    refreshOptions();
                })
                .setNegativeButton("Скасувати", null).show();
    }

    /** Title of the driver dialog: this phone's GPU and the driver that suits it (GpuAdvice). */
    private android.view.View driverAdviceTitle() {
        String renderer = GpuAdvice.renderer(this);
        float density = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding = Math.round(22 * density);
        box.setPadding(padding, padding, padding, Math.round(6 * density));
        android.widget.TextView title = new android.widget.TextView(this);
        title.setText("Драйвер Vulkan");
        title.setTextSize(20);
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        android.widget.TextView advice = new android.widget.TextView(this);
        advice.setText((renderer.isEmpty() ? "" : "GPU: " + renderer + "\n") + GpuAdvice.advice(GpuAdvice.family(renderer)));
        advice.setTextSize(14);
        advice.setTextColor(0xCCFFFFFF);
        advice.setPadding(0, Math.round(8 * density), 0, 0);
        box.addView(title);
        box.addView(advice);
        return box;
    }

    private void chooseDriver() {
        List<GpuDrivers.Driver> drivers = GpuDrivers.list(this);
        String[] names = new String[drivers.size() + 1];
        names[0] = "Системний драйвер";
        int selected = 0;
        for (int i = 0; i < drivers.size(); ++i) {
            names[i + 1] = drivers.get(i).name;
            if (drivers.get(i).id.equals(GpuDrivers.selectedId(this))) selected = i + 1;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setCustomTitle(driverAdviceTitle())
                .setSingleChoiceItems(names, selected, (dialog, which) -> {
                    GpuDrivers.select(this, which == 0 ? "" : drivers.get(which - 1).id);
                    refreshOptions(); dialog.dismiss();
                    String renderer = GpuAdvice.renderer(this);
                    if (which > 0 && GpuAdvice.mismatched(GpuAdvice.family(renderer), drivers.get(which - 1).name))
                        message("Драйвер Vulkan", String.format(java.util.Locale.ROOT, "Цей драйвер не для вашої GPU (%s): гра, ймовірно, не запуститься. Виберіть системний драйвер або драйвер для вашої GPU.", renderer));
                })
                .setPositiveButton("Імпортувати ZIP", (dialog, which) -> startActivityForResult(
                        new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),
                        REQUEST_DRIVER_ZIP))
                .setNeutralButton("Видалити вибраний", (dialog, which) -> {
                    GpuDrivers.Driver driver = GpuDrivers.selected(this);
                    if (driver == null) return;
                    try { GpuDrivers.remove(this, driver); refreshOptions(); }
                    catch (java.io.IOException error) { message("Драйвер Vulkan", error.getMessage()); }
                })
                .setNegativeButton("Назад", null).show();
    }

    private void probeDriver(boolean thenPlay) {
        playAfterProbe = thenPlay;
        play.setEnabled(false);
        startActivityForResult(new Intent(this, GpuProbeActivity.class), REQUEST_DRIVER_PROBE);
    }

    private void showDriverReport(String report) {
        play.setEnabled(true);
        try {
            org.json.JSONObject gpu = new org.json.JSONObject(report);
            boolean failed = gpu.optBoolean("driverLoadFailed") || gpu.has("probeError");
            if (playAfterProbe && !failed && gpu.optBoolean("compatible")) { playAfterProbe = false; launch(); return; }
            // The player pressed PLAY: a driver that loads but lacks a feature the
            // probe checks may still run the game (issue #1107), so offer it.
            boolean wantedToPlay = playAfterProbe && !failed;
            playAfterProbe = false;
            String text = failed ? "Не вдалося використати драйвер: " + gpu.optString("probeError", "помилка запуску Vulkan.")
                    : "GPU: " + gpu.optString("gpu") + "\nVulkan: " + gpu.optString("vulkan")
                      + "\nДрайвер: " + gpu.optString("driverName", "—") + " " + gpu.optString("driverInfo", "")
                      + "\nТекстури BC: " + (gpu.optBoolean("bcTextures") ? "на GPU" : "конвертуються на CPU")
                      + (gpu.optString("vertexFormatsMissing").isEmpty() ? ""
                              : "\nНепідтримувані типи вершин: " + gpu.optString("vertexFormatsMissing"))
                      + "\n" + (gpu.optBoolean("compatible") ? "Сумісно з грою."
                              : "Бракує функцій: " + gpu.optJSONArray("missing"));
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Перевірка драйвера Vulkan").setMessage(text).setPositiveButton("Гаразд", null)
                    .setNeutralButton("Використати системний драйвер", (dialog, which) -> { GpuDrivers.select(this, ""); refreshOptions(); })
                    .setNegativeButton(wantedToPlay ? "Грати все одно" : null, wantedToPlay ? (dialog, which) -> launch() : null)
                    .show();
        } catch (Exception error) { message("Перевірка драйвера Vulkan", "Неприпустима діагностика: " + error.getMessage()); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_DRIVER_PROBE) {
            showDriverReport(resultCode == RESULT_OK && data != null ? data.getStringExtra("gpu_report")
                    : "{\"probeError\":\"Перевірку закрито або скасовано.\",\"driverLoadFailed\":true}");
        } else if (requestCode == REQUEST_DRIVER_ZIP && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri zip = data.getData();
            status.setText("Імпорт драйвера Vulkan…");
            worker.execute(() -> {
                try {
                    GpuDrivers.Driver driver = GpuDrivers.importZip(this, zip);
                    main.post(() -> {
                        GpuDrivers.select(this, driver.id); refresh();
                        status.setText("Драйвер імпортовано: " + driver.name + ". Натисніть «Перевірити драйвер», щоб перевірити.");
                    });
                } catch (Exception error) {
                    main.post(() -> { refresh(); message("Драйвер Vulkan", "Не вдалося імпортувати драйвер: " + error.getMessage()); });
                }
            });
        }
    }

    // ---- Updates and reports ---------------------------------------------------------------------------

    private void checkUpdates(boolean manual) {
        if (checkingUpdates) return;
        checkingUpdates = true;
        if (optionsList != null) refreshOptions();
        ReleaseUpdates.check(this, manual, result -> {
            checkingUpdates = false;
            if (isFinishing() || isDestroyed()) return;
            refreshOptions();
            if (result.error != null) { if (manual) message("Оновлення", result.error); return; }
            if (!ReleaseVersion.newer(result.tag, ReleaseUpdates.installed(this))) {
                if (manual) message("Оновлення", "У вас версія " + ReleaseUpdates.installed(this)
                        + ". Новішої версії на GitHub немає.");
                return;
            }
            android.content.SharedPreferences updates = ReleaseUpdates.prefs(this);
            if (!manual && result.tag.equals(updates.getString("notified_tag", ""))) return;
            updates.edit().putString("notified_tag", result.tag).apply();
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Доступна нова версія: " + result.tag)
                    .setMessage("Можна завантажити її з GitHub або продовжити грати в цій версії. Встановіть APK поверх "
                            + "поточної, щоб зберегти збереження та налаштування.")
                    .setPositiveButton("Оновити", (dialog, which) -> openUrl(Uri.parse(result.url)))
                    .setNegativeButton("Пізніше", null).show();
        });
    }

    /**
     * Opens a GitHub issue with the error lines of the last session already written: most players
     * cannot attach a file. The longer log is left on the clipboard, and the full ZIP can still be
     * saved when a developer asks for it.
     */
    private void prepareReport(String crash) {
        status.setText("Підготовка журналу…");
        worker.execute(() -> {
            try {
                Diagnostics.Issue issue = Diagnostics.issue(this, crash);
                main.post(() -> {
                    refresh();
                    if (isFinishing() || isDestroyed()) return;
                    new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle("Повідомити на GitHub")
                            .setMessage("Відкриється GitHub із уже вписаними рядками помилок гри. Достатньо описати, що сталося, і натиснути кнопку надсилання; нічого прикріплювати не потрібно.\n\nТекст буде публічним: він містить модель вашого телефона та журнал гри. Довший журнал скопійовано, якщо його попросять: достатньо вставити його в коментар.")
                            .setPositiveButton("Відкрити GitHub", (dialog, which) -> {
                                try {
                                    ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(
                                            android.content.ClipData.newPlainText("log", issue.log));
                                } catch (RuntimeException ignored) { }  // only a convenience
                                openUrl(issue.uri);
                            })
                            .setNeutralButton("Зберегти ZIP", (dialog, which) -> saveReportZip())
                            .setNegativeButton("Скасувати", null).show();
                });
            } catch (Exception error) {
                main.post(() -> { refresh(); message("Повідомити про проблему", "Не вдалося підготувати журнал: " + error.getMessage()); });
            }
        });
    }

    private void saveReportZip() {
        worker.execute(() -> {
            try {
                String location = Diagnostics.saveToDownloads(this, Diagnostics.createReport(this));
                main.post(() -> message("Зберегти ZIP", "Збережено у: " + location));
            } catch (Exception error) {
                main.post(() -> message("Повідомити про проблему", "Не вдалося підготувати журнал: " + error.getMessage()));
            }
        });
    }

    private void openUrl(Uri uri) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); }
        catch (android.content.ActivityNotFoundException error) { message("GitHub", "Немає браузера, щоб відкрити " + uri); }
    }

    // ---- Launch ----------------------------------------------------------------------------------------

    private void play() {
        if (suggest64BitApk()) return;
        if (warnUnsupportedMods()) return;
        if (suggestLighterSettings()) return;
        if (android.os.Process.is64Bit() && GpuDrivers.selected(this) != null) probeDriver(true);
        else launch();
    }

    // SoCs whose GPU cannot run the game at 75-100% resolution: PowerVR BXM/GE83xx,
    // Mali-G52/G57 MC1-2, Adreno 610/613/619. Moto g54 reports (MT6855) showed lag and
    // audio cuts at native resolution. Asked once; the options stay the player's.
    private static final String[] WEAK_GPU_SOCS = {"MT6855", "MT6765", "MT6762", "MT6768", "MT6769", "MT6785",
            "MT6789", "MT6833", "MT6835", "T606", "T612", "T616", "T618", "UMS9230", "SC9863", "SM6225", "SM4350",
            "SM4450", "SM6115"};

    // A 64-bit phone running the 32-bit APK: slower code and no Turnip/PanVK drivers.
    // About 40 reports in two weeks came from such phones (Dimensity 7050, Helio G85/G99,
    // Snapdragon 4 Gen 2). The arm64 APK installs over this one and keeps the saves.
    // Asked once.
    // .asi/.dll/.exe files in the mods folder cannot run: the game is the lifted original
    // executable. Said once for each set of such files.
    private boolean warnUnsupportedMods() {
        if (!GameOptions.get(this, GameOptions.MODS).equals("on")) return false;
        List<String> code = GameMods.unsupported();
        String key = String.join("|", code);
        if (code.isEmpty() || key.equals(GameOptions.prefs(this).getString("mods_unsupported_shown", ""))) return false;
        GameOptions.prefs(this).edit().putString("mods_unsupported_shown", key).apply();
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Несумісні моди")
                .setMessage(String.format("Ці файли в папці mods є програмами (.asi, .dll або .exe) і не можуть працювати на Android: гра — це трансляція оригінального виконуваного файлу. Їх проігноровано. Моди даних (автомобілі, текстури, вініли...) працюють.\n\n%s", String.join("\n", code)))
                .setPositiveButton("Грати так", (dialog, which) -> play())
                .show();
        return true;
    }

    private boolean suggest64BitApk() {
        if (android.os.Process.is64Bit() || Build.SUPPORTED_64_BIT_ABIS.length == 0
                || GameOptions.prefs(this).getBoolean("abi_asked", false)) return false;
        GameOptions.prefs(this).edit().putBoolean("abi_asked", true).apply();
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Доступна 64-бітна версія")
                .setMessage("Ваш телефон 64-бітний, але встановлено 32-бітний APK (armeabi-v7a). APK arm64 працює швидше й підтримує драйвери Turnip і PanVK. Він встановлюється поверх цієї версії та зберігає збереження й налаштування.")
                .setPositiveButton("Завантажити arm64", (dialog, which) -> openUrl(Uri.parse(ReleaseUpdates.LATEST_PAGE)))
                .setNegativeButton("Грати так", (dialog, which) -> play())
                .show();
        return true;
    }

    private boolean suggestLighterSettings() {
        if (Build.VERSION.SDK_INT < 31 || GameOptions.prefs(this).getBoolean("light_settings_asked", false)) return false;
        String soc = Build.SOC_MODEL == null ? "" : Build.SOC_MODEL.toUpperCase(java.util.Locale.ROOT);
        boolean weak = false;
        for (String model : WEAK_GPU_SOCS) if (soc.contains(model)) weak = true;
        String resolution = GameOptions.get(this, GameOptions.RESOLUTION);
        if (!weak || !(resolution.equals("100") || resolution.equals("75"))) return false;
        GameOptions.prefs(this).edit().putBoolean("light_settings_asked", true).apply();
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Налаштування для вашого телефона")
                .setMessage("GPU цього телефона не тягне нативну роздільність або 75%: гра повільна, а звук переривається. Використати роздільність 50%? Потім це можна змінити в параметрах.")
                .setPositiveButton("Використати легкі налаштування", (dialog, which) -> {
                    GameOptions.prefs(this).edit().putString(GameOptions.RESOLUTION, "50").apply();
                    refreshOptions();
                    play();
                })
                .setNegativeButton("Грати так", (dialog, which) -> play())
                .show();
        return true;
    }

    private void launch() {
        // Each launch uses a fresh guest machine in the dedicated :game process.
        android.app.ActivityManager manager = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        List<android.app.ActivityManager.RunningAppProcessInfo> processes = manager.getRunningAppProcesses();
        if (processes != null) for (android.app.ActivityManager.RunningAppProcessInfo process : processes)
            if (process.uid == android.os.Process.myUid() && process.processName.equals(getPackageName() + ":game"))
                android.os.Process.killProcess(process.pid);
        DisplayMetrics metrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
        int[] size = GameOptions.renderSize(this, Math.max(metrics.widthPixels, metrics.heightPixels),
                Math.min(metrics.widthPixels, metrics.heightPixels));
        String[] loader = GpuDrivers.loaderArguments(this);
        startActivity(new Intent(this, GameActivity.class)
                .putExtra("language", GameOptions.language(this))
                .putExtra("renderWidth", size[0]).putExtra("renderHeight", size[1])
                .putExtra("frameCap", Integer.parseInt(GameOptions.get(this, GameOptions.FPS)))
                .putExtra("widescreen", GameOptions.get(this, GameOptions.WIDESCREEN).equals("on"))
                .putExtra("mods", GameOptions.get(this, GameOptions.MODS).equals("on"))
                .putExtra("minimapTop", GameOptions.get(this, GameOptions.MINIMAP).equals("top"))
                .putExtra("backBuffers", Integer.parseInt(GameOptions.get(this, GameOptions.LATENCY)))
                .putExtra("cpuTextures", GameOptions.get(this, GameOptions.TEXTURES).equals("cpu"))
                .putExtra("padJoystick", GameOptions.get(this, GameOptions.GAMEPAD).equals("directinput"))
                .putExtra("gamepadMap", GameOptions.gamepadMap(this))
                .putExtra("onlineServer", GameOptions.onlineServer(this))
                .putExtra("driverLoader", loader));
    }

    // ---- Storage ---------------------------------------------------------------------------------------

    private static File gameRoot() { return new File(Environment.getExternalStorageDirectory(), "nfsu1"); }

    private boolean allowed() {
        return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager()
            : checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestAccess() {
        if (Build.VERSION.SDK_INT >= 30)
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
        else requestPermissions(new String[] {Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        refresh();
    }

    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }

    // ---- Widgets ---------------------------------------------------------------------------------------

    private void addCheck(String name, boolean ok, boolean required) {
        TextView row = label((ok ? "✓  " : required ? "✗  " : "!  ") + name + (ok || required ? "" : " · необов’язково"), 13,
                ok ? 0xFF7CD992 : required ? 0xFFFF6B6B : 0xFFFFC857, false);
        row.setPadding(0, dp(2), 0, dp(2));
        checksList.addView(row);
    }

    private View optionRow(String title, String value, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x16FF7A1A);
        bg.setCornerRadius(dp(10));
        row.setBackground(bg);
        row.setClickable(true);
        row.setOnClickListener(v -> onClick.run());
        row.addView(label(title, 14, Color.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView current = label(value + "  ›", 13, ACCENT, true);
        current.setGravity(Gravity.END);
        row.addView(current, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(5);
        row.setLayoutParams(lp);
        return row;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC1C0D08);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), 0x44FF7A1A);
        card.setBackground(bg);
        return card;
    }

    // The ports' official developer channel.
    static final String CHANNEL = "https://www.youtube.com/@daniel54bhp";
    private void openChannel() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(CHANNEL))); }
        catch (android.content.ActivityNotFoundException e) { android.widget.Toast.makeText(this, CHANNEL, android.widget.Toast.LENGTH_LONG).show(); }
    }

    private Button actionButton(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(primary ? 0xFF1F0802 : Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, primary ? 22 : 15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setLetterSpacing(primary ? .12f : 0f);
        GradientDrawable bg = primary
                ? new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xFFFFB13D, 0xFFE3261B})
                : new GradientDrawable();
        if (!primary) { bg.setColor(0x22FFFFFF); bg.setStroke(dp(1), 0x55FFFFFF); }
        bg.setCornerRadius(dp(14));
        b.setBackground(bg);
        b.setStateListAnimator(null);
        return b;
    }

    private TextView label(String text, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) { t.setTypeface(Typeface.DEFAULT_BOLD); t.setLetterSpacing(.06f); }
        return t;
    }

    private void message(String title, String text) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title).setMessage(text).setPositiveButton("Гаразд", null).show();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
