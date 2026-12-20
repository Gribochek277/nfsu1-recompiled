package com.nfsu1.androidevolved;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Launcher options. GameActivity reads them when the game process starts and hands them to the native
 * runtime before the guest boots; changing one takes effect on the next JUGAR.
 */
final class GameOptions {
    static final class Option {
        final String key, title, defaultValue;
        final String[] values, labels;
        Option(String key, String title, String defaultValue, String[] values, String[] labels) {
            this.key = key; this.title = title; this.defaultValue = defaultValue; this.values = values; this.labels = labels;
        }
        String label(String value) {
            for (int i = 0; i < values.length; i++) if (values[i].equals(value)) return labels[i];
            return value;
        }
    }

    static final String RESOLUTION = "resolution", FPS = "fps", WIDESCREEN = "widescreen", LATENCY = "latency",
            TEXTURES = "textures", MINIMAP = "minimap", LANGUAGE = "language", GAMEPAD = "gamepad", MODS = "mods";

    static final Option[] ALL = {
            new Option(RESOLUTION, "Внутрішня роздільність", "75",
                    new String[] {"100", "75", "50", "720"},
                    new String[] {"Нативна · максимальна якість", "75% · збалансована", "50% · максимальна продуктивність",
                            "1280×720 · 16:9"}),
            new Option(FPS, "Обмеження FPS", "120",
                    new String[] {"30", "60", "90", "120", "0"},
                    new String[] {"30 FPS · економить батарею", "60 FPS", "90 FPS", "120 FPS", "Без обмеження"}),
            new Option(WIDESCREEN, "Широкий екран", "on",
                    new String[] {"on", "off"},
                    new String[] {"HUD і камера виправлені", "Оригінал 4:3 розтягнутий"}),
            new Option(MINIMAP, "Мінікарта", "top",
                    new String[] {"top", "bottom"},
                    new String[] {"Зверху ліворуч", "Знизу ліворуч (оригінал)"}),
            new Option(LATENCY, "Синхронізація CPU/GPU", "2",
                    new String[] {"2", "1"},
                    new String[] {"Продуктивність · CPU і GPU паралельно", "Низька затримка · менше FPS"}),
            new Option(TEXTURES, "Стиснені текстури", "auto",
                    new String[] {"auto", "cpu"},
                    new String[] {"Автоматично · GPU, якщо підтримує", "Конвертувати на CPU · сумісність"}),
            // As keyboard: RT accelerates, LT brakes, A handbrake, B nitrous, the
            // layout players expect. The game's own joystick defaults put
            // accelerate/brake on B/A (issue #45).
            new Option(GAMEPAD, "Геймпад Bluetooth/USB", "keys",
                    new String[] {"keys", "directinput"},
                    new String[] {"Як клавіатура · RT газ, LT гальмо", "Джойстик DirectInput · розкладка гри"}),
            new Option(MODS, "Моди (папка mods)", "on",
                    new String[] {"on", "off"},
                    new String[] {"Увімкнено · завантажуються з папки mods", "Вимкнено · оригінальна гра"}),
    };

    // Gamepad button remapping for the keyboard-emulation mode. Buttons are the
    // native GamepadInput::Button indices: A, B, X, Y, L1, R1, L2, R2, Start,
    // Select, ThumbL, ThumbR (the D-pad and sticks are fixed driving controls).
    static final String GAMEPAD_MAP = "gamepad_map";
    static final String[] GAMEPAD_ACTION_TITLES = {
            "Ручник", "Нітро", "Камера", "Огляд назад", "Передача вгору", "Передача вниз",
            "Скидання авто", "Пауза"
    };
    static final String[] GAMEPAD_BUTTON_NAMES = {
            "A", "B", "X", "Y", "LB (L1)", "RB (R1)", "LT (L2)", "RT (R2)",
            "Start", "Back / Select", "L3 (лівий стік)", "R3 (правий стік)"
    };
    static final int[] GAMEPAD_DEFAULT_MAP = {0, 1, 2, 3, 5, 4, 9, 8};

    static int[] gamepadMap(Context context) {
        int[] map = GAMEPAD_DEFAULT_MAP.clone();
        String saved = prefs(context).getString(GAMEPAD_MAP, "");
        if (saved != null && !saved.isEmpty()) {
            String[] parts = saved.split(",");
            // Saved mappings from before the Reset action had 7 slots: slot 6 was Pause.
            boolean olderFormat = parts.length == GAMEPAD_ACTION_TITLES.length - 1;
            for (int i = 0; i < parts.length; i++) {
                int slot = olderFormat && i == 6 ? 7 : i;
                if (slot >= map.length) break;
                try {
                    int button = Integer.parseInt(parts[i].trim());
                    if (button >= 0 && button < GAMEPAD_BUTTON_NAMES.length) map[slot] = button;
                } catch (NumberFormatException ignored) { }
            }
        }
        return map;
    }

    static boolean defaultGamepadMap(Context context) {
        int[] map = gamepadMap(context);
        for (int i = 0; i < map.length; i++) if (map[i] != GAMEPAD_DEFAULT_MAP[i]) return false;
        return true;
    }

    static void setGamepadButton(Context context, int action, int button) {
        int[] map = gamepadMap(context);
        int previous = map[action];
        for (int i = 0; i < map.length; i++) if (i != action && map[i] == button) map[i] = previous;
        map[action] = button;
        StringBuilder saved = new StringBuilder();
        for (int i = 0; i < map.length; i++) {
            if (i > 0) saved.append(',');
            saved.append(map[i]);
        }
        prefs(context).edit().putString(GAMEPAD_MAP, saved.toString()).apply();
    }

    static void resetGamepadMap(Context context) {
        prefs(context).edit().remove(GAMEPAD_MAP).apply();
    }

    private static final String PREFS = "nfsu1_game";

    private GameOptions() {}

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Option find(String key) {
        for (Option o : ALL) if (o.key.equals(key)) return o;
        throw new IllegalArgumentException(key);
    }

    static String get(Context context, String key) {
        Option o = find(key);
        String value = prefs(context).getString(key, o.defaultValue);
        for (String allowed : o.values) if (allowed.equals(value)) return value;
        return o.defaultValue;
    }

    static void set(Context context, String key, String value) {
        prefs(context).edit().putString(key, value).apply();
    }

    static final String ONLINE_SERVER = "online_server", DEFAULT_ONLINE_SERVER = "eahub.eu";

    /** EA Nation replacement server: the game's *.ea.com hosts resolve to this name or IPv4 address. */
    static String onlineServer(Context context) {
        String value = prefs(context).getString(ONLINE_SERVER, DEFAULT_ONLINE_SERVER);
        return validServer(value) ? value : DEFAULT_ONLINE_SERVER;
    }

    static boolean validServer(String value) {
        return value != null && value.length() <= 253 && value.matches("[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*");
    }

    /** The game's language folder name (LANGUAGES/<file>.bin) chosen in the launcher. */
    static String language(Context context) {
        return prefs(context).getString(LANGUAGE, "Spanish");
    }

    /** Render size for the selected resolution on a display of width × height (landscape). */
    static int[] renderSize(Context context, int width, int height) {
        String value = get(context, RESOLUTION);
        if (value.equals("720")) return new int[] {1280, 720};
        float scale = Integer.parseInt(value) / 100f;
        return new int[] {Math.round(width * scale / 2f) * 2, Math.round(height * scale / 2f) * 2};
    }
}
