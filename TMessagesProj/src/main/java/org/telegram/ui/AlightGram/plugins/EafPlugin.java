package org.telegram.ui.AlightGram.plugins;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.Base64;

import java.io.File;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One AlightGram plugin (.eaf file).
 *
 * <pre>
 * // ==AlightGram Plugin==
 * // @id          hello_world
 * // @name        Hello World
 * // @version     1.0
 * // @author      @PageDevs
 * // @description Пример плагина
 * // @icon        👋            (emoji, or data:image/png;base64,...)
 * // ==/AlightGram Plugin==
 *
 * function onLoad() { AlightGram.toast("Привет!"); }
 * </pre>
 *
 * Everything after the header is JavaScript (ES5 + some ES6), run in a sandbox. See PLUGINS.md.
 */
public class EafPlugin {

    public static final String EXTENSION = ".eaf";
    public static final int MAX_FILE_SIZE = 2 * 1024 * 1024;

    private static final Pattern ID_PATTERN = Pattern.compile("^[A-Za-z0-9_.\\-]{1,64}$");
    private static final Pattern META_PATTERN = Pattern.compile("^\\s*//\\s*@([A-Za-z_]+)\\s*(.*?)\\s*$");

    public String id;
    public String name;
    public String version = "1.0";
    public String author;
    public String description;
    /** Emoji / short text icon. */
    public String iconText;
    /** Decoded image icon (from a data: URI). */
    public Bitmap iconBitmap;

    public String source;
    public File file;

    /** Runtime state (managed by {@link PluginManager}). */
    public boolean enabled;
    public boolean pinned;
    public long installDate;
    public String error;
    PluginRuntime runtime;

    public boolean isLoaded() {
        return runtime != null;
    }

    public boolean hasSettings() {
        return runtime != null && runtime.hasFunction("getSettings");
    }

    /** First letter of the name — fallback avatar. */
    public String getLetter() {
        if (TextUtils.isEmpty(name)) return "?";
        return name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    }

    /**
     * Parses the header of an .eaf file.
     * @throws IllegalArgumentException with a human readable reason if the file is not a valid plugin
     */
    public static EafPlugin parse(String source) {
        if (source == null || source.trim().isEmpty()) {
            throw new IllegalArgumentException("файл пустой");
        }
        if (source.length() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("файл больше 2 МБ");
        }
        if (source.charAt(0) == '﻿') {
            source = source.substring(1);
        }
        final EafPlugin plugin = new EafPlugin();
        plugin.source = source;

        final String[] lines = source.split("\r?\n", -1);
        boolean inHeader = false;
        boolean headerFound = false;
        for (String line : lines) {
            final String trimmed = line.trim();
            if (trimmed.matches("^//\\s*==\\s*AlightGram( Plugin)?\\s*==\\s*$")) {
                inHeader = true;
                headerFound = true;
                continue;
            }
            if (trimmed.matches("^//\\s*==\\s*/\\s*AlightGram( Plugin)?\\s*==\\s*$")) {
                break;
            }
            if (!inHeader) {
                if (trimmed.isEmpty() || trimmed.startsWith("//")) {
                    continue;
                }
                break; // header must be at the top
            }
            final Matcher m = META_PATTERN.matcher(line);
            if (!m.matches()) {
                continue;
            }
            final String key = m.group(1).toLowerCase(Locale.ROOT);
            final String value = m.group(2);
            switch (key) {
                case "id": plugin.id = value; break;
                case "name": plugin.name = value; break;
                case "version": plugin.version = value; break;
                case "author": plugin.author = value; break;
                case "description":
                    plugin.description = TextUtils.isEmpty(plugin.description) ? value : plugin.description + "\n" + value;
                    break;
                case "icon": plugin.parseIcon(value); break;
            }
        }
        if (!headerFound) {
            throw new IllegalArgumentException("нет заголовка // ==AlightGram Plugin==");
        }
        if (TextUtils.isEmpty(plugin.id) || !ID_PATTERN.matcher(plugin.id).matches()) {
            throw new IllegalArgumentException("неверный @id (латиница, цифры, _ . -)");
        }
        if (TextUtils.isEmpty(plugin.name)) {
            throw new IllegalArgumentException("не указано @name");
        }
        if (plugin.name.length() > 64) plugin.name = plugin.name.substring(0, 64);
        if (plugin.version != null && plugin.version.length() > 32) plugin.version = plugin.version.substring(0, 32);
        if (plugin.author != null && plugin.author.length() > 64) plugin.author = plugin.author.substring(0, 64);
        if (plugin.description != null && plugin.description.length() > 1024) plugin.description = plugin.description.substring(0, 1024);
        return plugin;
    }

    private void parseIcon(String value) {
        if (TextUtils.isEmpty(value)) return;
        if (value.startsWith("data:image/")) {
            final int comma = value.indexOf(',');
            if (comma > 0 && value.substring(0, comma).contains(";base64")) {
                try {
                    final byte[] bytes = Base64.decode(value.substring(comma + 1), Base64.DEFAULT);
                    final BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                    int sample = 1;
                    while (options.outWidth / sample > 256 || options.outHeight / sample > 256) sample *= 2;
                    options.inJustDecodeBounds = false;
                    options.inSampleSize = sample;
                    iconBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                } catch (Exception ignore) {
                    iconBitmap = null;
                }
            }
        } else if (value.codePointCount(0, value.length()) <= 8) {
            iconText = value;
        }
    }
}
