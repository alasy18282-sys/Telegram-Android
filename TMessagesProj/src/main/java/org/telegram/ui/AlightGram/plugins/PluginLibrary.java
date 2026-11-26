package org.telegram.ui.AlightGram.plugins;

import android.content.res.AssetManager;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * AlightGram: "Библиотека плагинов".
 *
 * Reads a catalog of published plugins. By default the catalog and the plugin files are bundled
 * in the app ({@code assets/alightgram_plugins/}), so the library works offline. To serve the
 * catalog from the AlightGram server, point {@link #remoteCatalogUrl} at it — a plain HTTPS URL
 * to a catalog.json whose entries carry a {@code url} to each .eaf. Installing always goes through
 * {@link PluginScanner}, remote entries included.
 */
public class PluginLibrary {

    private static final String ASSET_DIR = "alightgram_plugins";

    /** Optional: catalog.json on the AlightGram server. Null = use the bundled catalog only. */
    public static String remoteCatalogUrl = null;

    public static class Entry {
        public String id;
        public String name;
        public String author;
        public String version;
        public String icon;
        public String description;
        /** Bundled plugin file name inside the asset dir. */
        public String assetFile;
        /** Remote .eaf url (for catalogs served from a server). */
        public String url;

        public boolean isBundled() {
            return !TextUtils.isEmpty(assetFile);
        }
    }

    /** Loads the bundled catalog. Never throws — returns an empty list on any problem. */
    public static List<Entry> loadBundled() {
        final List<Entry> result = new ArrayList<>();
        try {
            final AssetManager assets = ApplicationLoader.applicationContext.getAssets();
            final String json;
            try (InputStream in = assets.open(ASSET_DIR + "/catalog.json")) {
                json = new String(readAll(in), StandardCharsets.UTF_8);
            }
            final JSONObject root = new JSONObject(json);
            final JSONArray plugins = root.optJSONArray("plugins");
            if (plugins == null) {
                return result;
            }
            for (int i = 0; i < plugins.length(); i++) {
                final JSONObject o = plugins.optJSONObject(i);
                if (o == null) continue;
                final Entry e = new Entry();
                e.id = o.optString("id");
                e.name = o.optString("name");
                e.author = o.optString("author");
                e.version = o.optString("version", "1.0");
                e.icon = o.optString("icon", null);
                e.description = o.optString("description");
                e.assetFile = o.optString("file", null);
                if (!TextUtils.isEmpty(e.id) && !TextUtils.isEmpty(e.name) && !TextUtils.isEmpty(e.assetFile)) {
                    result.add(e);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        return result;
    }

    /** Reads the .eaf source of a bundled library entry. */
    public static String readBundledSource(Entry entry) {
        try {
            final AssetManager assets = ApplicationLoader.applicationContext.getAssets();
            try (InputStream in = assets.open(ASSET_DIR + "/" + entry.assetFile)) {
                return new String(readAll(in), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        final byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > EafPlugin.MAX_FILE_SIZE) {
                throw new IllegalArgumentException("too big");
            }
        }
        return out.toByteArray();
    }
}
