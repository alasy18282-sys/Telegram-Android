package org.telegram.ui.AlightGram.fonts;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * "Кастомные шрифты": built-in Android font families + fonts added by the user (.ttf, optimized on import).
 *
 * Only one font is active. It is applied once, at app start ({@link #applyAtStartup()}):
 *  - Telegram's own bold / italic fonts (AndroidUtilities.getTypeface) are replaced by the custom font;
 *  - the system default font of the process (regular text everywhere) is replaced through Typeface internals.
 * That is why switching a font needs a restart of AlightGram.
 */
public class FontManager {

    public static final String USER_PREFIX = "user_";

    public static class FontEntry {
        public String id;
        public String name;
        public String description;
        /** Android family name for built-in fonts. */
        public String family;
        /** File for user fonts. */
        public File file;
        public int originalSize;
        public int optimizedSize;

        public boolean isUser() {
            return file != null;
        }
    }

    private static final String[][] BUILT_IN = {
        // id, family, name, description
        { "sys_serif", "serif", "Serif", "Классический шрифт с засечками — как в книгах" },
        { "sys_light", "sans-serif-light", "Roboto Light", "Тонкое начертание стандартного шрифта" },
        { "sys_condensed", "sans-serif-condensed", "Roboto Condensed", "Узкий — в строку помещается больше текста" },
        { "sys_mono", "monospace", "Моноширинный", "Все буквы одинаковой ширины — как в коде" },
        { "sys_serif_mono", "serif-monospace", "Печатная машинка", "Моноширинный шрифт с засечками" },
        { "sys_smallcaps", "sans-serif-smallcaps", "Капитель", "Строчные буквы в виде маленьких заглавных" },
        { "sys_casual", "casual", "Casual", "Простой рукописный шрифт" },
        { "sys_cursive", "cursive", "Cursive", "Каллиграфический, с наклоном" },
    };

    private static volatile FontManager instance;

    public static FontManager getInstance() {
        if (instance == null) {
            synchronized (FontManager.class) {
                if (instance == null) {
                    instance = new FontManager();
                }
            }
        }
        return instance;
    }

    private final HashMap<String, Typeface> typefaceCache = new HashMap<>();

    /** Font applied at this app start (switching needs a restart). */
    private static volatile Typeface startupTypeface;
    private static final HashMap<String, Typeface> assetReplacements = new HashMap<>();

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("alightgram_fonts", Context.MODE_PRIVATE);
    }

    public static File getFontsDir() {
        final File dir = new File(ApplicationLoader.getFilesDirFixed(), "alightgram_fonts");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    /* ---------------------------------------------------------------- list ---------------------------------------------------------------- */

    public ArrayList<FontEntry> getBuiltInFonts() {
        final ArrayList<FontEntry> list = new ArrayList<>();
        for (String[] f : BUILT_IN) {
            final FontEntry e = new FontEntry();
            e.id = f[0];
            e.family = f[1];
            e.name = f[2];
            e.description = f[3];
            list.add(e);
        }
        return list;
    }

    public ArrayList<FontEntry> getUserFonts() {
        final ArrayList<FontEntry> list = new ArrayList<>();
        final File[] files = getFontsDir().listFiles();
        if (files == null) return list;
        final SharedPreferences p = prefs();
        for (File file : files) {
            final String fileName = file.getName();
            if (!fileName.endsWith(".ttf")) continue;
            final String id = fileName.substring(0, fileName.length() - 4);
            final FontEntry e = new FontEntry();
            e.id = id;
            e.file = file;
            e.name = p.getString("name_" + id, id);
            e.originalSize = p.getInt("orig_" + id, (int) file.length());
            e.optimizedSize = (int) file.length();
            e.description = p.getString("desc_" + id, null);
            list.add(e);
        }
        java.util.Collections.sort(list, (a, b) -> Long.compare(prefs().getLong("date_" + b.id, 0), prefs().getLong("date_" + a.id, 0)));
        return list;
    }

    public FontEntry findFont(String id) {
        if (TextUtils.isEmpty(id)) return null;
        for (FontEntry e : getBuiltInFonts()) if (e.id.equals(id)) return e;
        for (FontEntry e : getUserFonts()) if (e.id.equals(id)) return e;
        return null;
    }

    /* ---------------------------------------------------------------- active ---------------------------------------------------------------- */

    /** Selected font id ("" = standard Telegram font). Takes effect after restart. */
    public String getSelectedId() {
        return prefs().getString("active", "");
    }

    public void setSelected(String id) {
        prefs().edit().putString("active", id == null ? "" : id).apply();
    }

    /** Font id that is applied right now (chosen at app start). */
    public static String getAppliedId() {
        return appliedId;
    }

    private static String appliedId = "";

    public boolean needsRestart() {
        return !TextUtils.equals(getSelectedId(), appliedId);
    }

    public Typeface getTypeface(FontEntry entry) {
        if (entry == null) return null;
        synchronized (typefaceCache) {
            Typeface t = typefaceCache.get(entry.id);
            if (t == null) {
                try {
                    t = entry.isUser() ? Typeface.createFromFile(entry.file) : Typeface.create(entry.family, Typeface.NORMAL);
                } catch (Exception e) {
                    FileLog.e(e);
                    t = null;
                }
                if (t != null) typefaceCache.put(entry.id, t);
            }
            return t;
        }
    }

    /** true if the font has Cyrillic letters (otherwise Russian text falls back to the system font). */
    public boolean hasCyrillic(FontEntry entry) {
        final Typeface t = getTypeface(entry);
        if (t == null) return false;
        final Paint paint = new Paint();
        paint.setTypeface(t);
        return paint.hasGlyph("Ж") && paint.hasGlyph("я");
    }

    /* ---------------------------------------------------------------- import ---------------------------------------------------------------- */

    /** Reads, validates, optimizes and stores a user .ttf. Returns the new entry. @throws IllegalArgumentException */
    public FontEntry importFont(Uri uri, String displayName) {
        final byte[] data;
        try (InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalArgumentException("не удалось открыть файл");
            data = FontOptimizer.readAll(in);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("не удалось прочитать файл");
        }
        final FontOptimizer.Result result = FontOptimizer.optimize(data);

        final String id = USER_PREFIX + Long.toHexString(System.currentTimeMillis());
        final File file = new File(getFontsDir(), id + ".ttf");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(result.data);
        } catch (Exception e) {
            throw new IllegalArgumentException("не удалось сохранить шрифт");
        }
        // make sure Android can actually render it
        Typeface typeface = null;
        try {
            typeface = Typeface.createFromFile(file);
        } catch (Exception ignore) {
        }
        if (typeface == null || typeface == Typeface.DEFAULT) {
            file.delete();
            throw new IllegalArgumentException("Android не может открыть этот шрифт");
        }

        String name = result.familyName;
        if (TextUtils.isEmpty(name) && !TextUtils.isEmpty(displayName)) {
            name = displayName.replaceAll("(?i)\\.(ttf|otf)$", "");
        }
        if (TextUtils.isEmpty(name)) name = "Мой шрифт";
        prefs().edit()
            .putString("name_" + id, name)
            .putInt("orig_" + id, result.originalSize)
            .putLong("date_" + id, System.currentTimeMillis())
            .apply();
        return findFont(id);
    }

    public void deleteUserFont(FontEntry entry) {
        if (!entry.isUser()) return;
        if (entry.id.equals(getSelectedId())) setSelected("");
        entry.file.delete();
        synchronized (typefaceCache) {
            typefaceCache.remove(entry.id);
        }
        prefs().edit().remove("name_" + entry.id).remove("orig_" + entry.id).remove("date_" + entry.id).remove("desc_" + entry.id).apply();
    }

    /* ---------------------------------------------------------------- startup ---------------------------------------------------------------- */

    /** Called from ApplicationLoader.onCreate before any UI is created. */
    public static void applyAtStartup() {
        try {
            final FontManager manager = getInstance();
            final String id = manager.getSelectedId();
            final FontEntry entry = manager.findFont(id);
            final Typeface regular = manager.getTypeface(entry);
            if (entry == null || regular == null) {
                appliedId = "";
                return;
            }
            appliedId = id;
            startupTypeface = regular;
            final Typeface bold = derive(regular, 700, false);
            final Typeface italic = derive(regular, 400, true);
            final Typeface boldItalic = derive(regular, 700, true);

            // Telegram's own fonts (AndroidUtilities.getTypeface)
            assetReplacements.put("fonts/rmedium.ttf", bold);
            assetReplacements.put("fonts/rbold.ttf", bold);
            assetReplacements.put("fonts/rextrabold.ttf", derive(regular, 800, false));
            assetReplacements.put("fonts/rcondensedbold.ttf", bold);
            assetReplacements.put("fonts/ritalic.ttf", italic);
            assetReplacements.put("fonts/rmediumitalic.ttf", boldItalic);

            replaceSystemDefault(regular, bold, italic, boldItalic);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static Typeface derive(Typeface base, int weight, boolean italic) {
        if (Build.VERSION.SDK_INT >= 28) {
            return Typeface.create(base, weight, italic);
        }
        return Typeface.create(base, weight >= 600 ? (italic ? Typeface.BOLD_ITALIC : Typeface.BOLD) : (italic ? Typeface.ITALIC : Typeface.NORMAL));
    }

    /** Replacement for a Telegram asset font, or null to keep the original. */
    public static Typeface getAssetReplacement(String assetPath) {
        if (startupTypeface == null || assetPath == null) return null;
        return assetReplacements.get(assetPath);
    }

    public static boolean isCustomFontApplied() {
        return startupTypeface != null;
    }

    /**
     * Makes the font the default of the whole process: Typeface.DEFAULT / SANS_SERIF / DEFAULT_BOLD,
     * the per-style defaults, the "sans-serif" family and the native default used by Paint without a typeface.
     * Android hides some of these fields, so access is opened through HiddenApiBypass first. Every step is best-effort.
     */
    @SuppressWarnings("unchecked")
    private static void replaceSystemDefault(Typeface regular, Typeface bold, Typeface italic, Typeface boldItalic) {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("Landroid/graphics/Typeface;");
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        setStaticField("DEFAULT", regular);
        setStaticField("SANS_SERIF", regular);
        setStaticField("DEFAULT_BOLD", bold);
        try {
            final Field f = Typeface.class.getDeclaredField("sDefaults");
            f.setAccessible(true);
            f.set(null, new Typeface[] { regular, bold, italic, boldItalic });
        } catch (Throwable e) {
            FileLog.e(e);
        }
        try {
            final Field f = Typeface.class.getDeclaredField("sSystemFontMap");
            f.setAccessible(true);
            final Object value = f.get(null);
            if (value instanceof Map) {
                final Map<String, Typeface> map = (Map<String, Typeface>) value;
                try {
                    map.put("sans-serif", regular);
                    map.put("sans-serif-medium", bold);
                    map.put("roboto", regular);
                } catch (UnsupportedOperationException e) {
                    final Map<String, Typeface> copy = new HashMap<>(map);
                    copy.put("sans-serif", regular);
                    copy.put("sans-serif-medium", bold);
                    copy.put("roboto", regular);
                    f.set(null, copy);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        try {
            final Method m = Typeface.class.getDeclaredMethod("setDefault", Typeface.class);
            m.setAccessible(true);
            m.invoke(null, regular);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void setStaticField(String name, Typeface value) {
        try {
            final Field f = Typeface.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, value);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /* ---------------------------------------------------------------- restart ---------------------------------------------------------------- */

    public static void restartApp(Activity activity) {
        try {
            final Context context = activity.getApplicationContext();
            final Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            if (launch != null && launch.getComponent() != null) {
                final Intent restart = Intent.makeRestartActivityTask(launch.getComponent());
                context.startActivity(restart);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        Runtime.getRuntime().exit(0);
    }
}
