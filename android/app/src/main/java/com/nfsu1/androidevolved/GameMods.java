package com.nfsu1.androidevolved;

import android.os.Environment;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The mods folder (<game folder>/mods): each mod in its own folder, laid out like the game folder. The game
 * reads a mod's copy of a file instead of the original (game_mods.h in the native runtime); the game folder
 * itself is never changed. Only data files work: .asi, .dll and .exe files are program code the lifted
 * speed.exe cannot run.
 */
final class GameMods {
    private GameMods() {}

    static File gameRoot() { return new File(Environment.getExternalStorageDirectory(), "nfsu1"); }
    static File folder() { return new File(gameRoot(), "mods"); }

    private static String folded(String name) { return name.toLowerCase(Locale.ROOT); }

    private static Set<String> gameNames() {
        Set<String> names = new HashSet<>();
        String[] entries = gameRoot().list();
        if (entries != null) for (String entry : entries) names.add(folded(entry));
        return names;
    }

    /** Creates the folder and its instructions, so players find where mods go. */
    static void prepare() {
        File folder = folder();
        if (!folder.isDirectory() && !folder.mkdirs()) return;
        File readme = new File(folder, "LEEME.txt");
        if (readme.exists()) return;
        try (FileOutputStream output = new FileOutputStream(readme)) { output.write(README.getBytes(StandardCharsets.UTF_8)); }
        catch (Exception ignored) { }
    }

    /** Mod names in load order (a later one wins); "(mods)" stands for game folders copied straight into mods/. */
    static List<String> names() {
        List<String> names = new ArrayList<>();
        File[] entries = folder().listFiles();
        if (entries == null) return names;
        Set<String> game = gameNames();
        boolean loose = false;
        for (File entry : entries) {
            if (game.contains(folded(entry.getName()))) loose = true;
            else if (entry.isDirectory() && hasFiles(entry, 0)) names.add(entry.getName());
        }
        names.sort((a, b) -> folded(a).compareTo(folded(b)));
        if (loose) names.add(0, "(mods)");
        return names;
    }

    private static boolean hasFiles(File folder, int depth) {
        File[] entries = folder.listFiles();
        if (entries == null || depth > 8) return false;
        for (File entry : entries) if (entry.isFile() || hasFiles(entry, depth + 1)) return true;
        return false;
    }

    /** Program files in mods/ (.asi, .dll, .exe), relative to it; at most 12. */
    static List<String> unsupported() {
        List<String> found = new ArrayList<>();
        collect(folder(), "", found, 0);
        return found;
    }

    private static void collect(File folder, String prefix, List<String> found, int depth) {
        File[] entries = folder.listFiles();
        if (entries == null || depth > 8) return;
        Arrays.sort(entries);
        for (File entry : entries) {
            if (found.size() >= 12) return;
            String name = prefix + entry.getName();
            if (entry.isDirectory()) collect(entry, name + "/", found, depth + 1);
            else if (folded(name).endsWith(".asi") || folded(name).endsWith(".dll") || folded(name).endsWith(".exe")) found.add(name);
        }
    }

    /** One line for reports: the mods the game loads, and the files it cannot use. */
    static String describe(boolean enabled) {
        List<String> names = names();
        if (names.isEmpty()) return "немає";
        String text = (enabled ? "" : "вимкнено; ") + String.join(", ", names);
        List<String> code = unsupported();
        return code.isEmpty() ? text : text + "; несумісні: " + String.join(", ", code);
    }

    private static final String README =
            "Папка модів NFS Underground Android Evolved\n\n"
            + "Покладіть кожен мод в окрему папку всередині цієї, з тією самою структурою, що й папка гри:\n"
            + "  mods/МійМод/CARS/...\n  mods/МійМод/GLOBAL/...\n"
            + "Гра читає файли мода замість оригінальних. Папка гри не змінюється:\n"
            + "щоб прибрати мод, видаліть його папку або вимкніть моди в параметрах лаунчера.\n\n"
            + "- Якщо два моди змінюють один файл, перемагає той, що йде останнім за алфавітом (використовуйте 01_, 02_...).\n"
            + "- Якщо мод лежить в іншій папці (МійМод/Need for Speed/CARS/...), це теж працює.\n"
            + "- Працюють лише моди файлів даних: автомобілі, текстури, вініли, траси, мови (.bin, .bun, .lzc...).\n"
            + "  Моди з .asi, .dll або зміненим .exe не працюють: гра — це трансляція оригінального speed.exe.\n"
            + "- Якщо гра падає з модом, вимкніть моди й спробуйте ще раз, перш ніж повідомляти про помилку.\n\n"
            + "Mods folder. Put each mod in its own folder here, laid out like the game folder (mods/MyMod/CARS/...).\n"
            + "The game reads the mod's files instead of the originals; the game folder is not changed. When two mods\n"
            + "change the same file, the one whose name sorts last wins. Only data mods work: .asi, .dll and .exe\n"
            + "files cannot run. Turn mods off in the launcher options before reporting a crash.\n";
}
