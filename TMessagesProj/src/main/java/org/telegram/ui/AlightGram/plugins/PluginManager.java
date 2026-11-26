package org.telegram.ui.AlightGram.plugins;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.Components.BulletinFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;

/**
 * AlightGram plugin system: installs, stores, loads and calls .eaf plugins.
 * All plugin code runs on the UI thread, in a sandbox, with a time limit per call.
 */
public class PluginManager implements NotificationCenter.NotificationCenterDelegate {

    private static volatile PluginManager instance;

    public static PluginManager getInstance() {
        if (instance == null) {
            synchronized (PluginManager.class) {
                if (instance == null) {
                    instance = new PluginManager();
                }
            }
        }
        return instance;
    }

    /** Set while a plugin itself sends a message, so onSendMessage is not called recursively. */
    static boolean sendingFromPlugin;

    private final LinkedHashMap<String, EafPlugin> plugins = new LinkedHashMap<>();
    private final LinkedHashMap<String, ArrayList<String>> logs = new LinkedHashMap<>();
    private boolean initialized;
    private boolean systemEnabled;

    private SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("alightgram_plugins", Context.MODE_PRIVATE);
    }

    public static File getPluginsDir() {
        final File dir = new File(ApplicationLoader.getFilesDirFixed(), "alightgram_plugins");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    /** Called once on app start (ApplicationLoader.postInitApplication). */
    public void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        systemEnabled = prefs().getBoolean("system_enabled", true);
        final File[] files = getPluginsDir().listFiles();
        if (files != null) {
            for (File file : files) {
                if (!file.getName().endsWith(EafPlugin.EXTENSION)) continue;
                try {
                    final EafPlugin plugin = EafPlugin.parse(readFile(file));
                    plugin.file = file;
                    plugin.enabled = prefs().getBoolean("enabled_" + plugin.id, true);
                    plugin.pinned = prefs().getBoolean("pinned_" + plugin.id, false);
                    plugin.installDate = prefs().getLong("date_" + plugin.id, file.lastModified());
                    plugins.put(plugin.id, plugin);
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
        }
        if (systemEnabled) {
            for (EafPlugin plugin : plugins.values()) {
                if (plugin.enabled) {
                    load(plugin);
                }
            }
        }
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            NotificationCenter.getInstance(a).addObserver(this, NotificationCenter.didReceiveNewMessages);
            NotificationCenter.getInstance(a).addObserver(this, NotificationCenter.openedChatChanged);
        }
    }

    /** Dialog id of the chat currently open on screen (0 = none). Exposed to plugins as AlightGram.getActiveChatId(). */
    private long openedDialogId;

    public long getOpenedDialogId() {
        return openedDialogId;
    }

    /* ---------------------------------------------------------------- state ---------------------------------------------------------------- */

    public boolean isSystemEnabled() {
        return systemEnabled;
    }

    /** "Включить систему плагинов": off → every plugin is unloaded, nothing is called. */
    public void setSystemEnabled(boolean enabled) {
        if (systemEnabled == enabled) return;
        systemEnabled = enabled;
        prefs().edit().putBoolean("system_enabled", enabled).apply();
        for (EafPlugin plugin : plugins.values()) {
            if (enabled && plugin.enabled) {
                load(plugin);
            } else {
                unload(plugin);
            }
        }
        notifyChanged();
    }

    /** Pinned first, then by install date (newest first). */
    public ArrayList<EafPlugin> getPlugins() {
        final ArrayList<EafPlugin> list = new ArrayList<>(plugins.values());
        Collections.sort(list, (a, b) -> {
            if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
            return Long.compare(b.installDate, a.installDate);
        });
        return list;
    }

    public EafPlugin getPlugin(String id) {
        return plugins.get(id);
    }

    public void setPluginEnabled(EafPlugin plugin, boolean enabled) {
        plugin.enabled = enabled;
        prefs().edit().putBoolean("enabled_" + plugin.id, enabled).apply();
        if (enabled && systemEnabled) {
            load(plugin);
        } else {
            unload(plugin);
            plugin.error = null;
        }
        notifyChanged();
    }

    public void setPinned(EafPlugin plugin, boolean pinned) {
        plugin.pinned = pinned;
        prefs().edit().putBoolean("pinned_" + plugin.id, pinned).apply();
        notifyChanged();
    }

    private void load(EafPlugin plugin) {
        if (plugin.runtime != null) return;
        plugin.error = null;
        final PluginRuntime runtime = new PluginRuntime(plugin);
        plugin.runtime = runtime;
        try {
            runtime.load();
        } catch (Throwable e) {
            FileLog.e(e);
            plugin.runtime = null;
            plugin.error = e.getMessage();
        }
    }

    private void unload(EafPlugin plugin) {
        if (plugin.runtime == null) return;
        final PluginRuntime runtime = plugin.runtime;
        plugin.runtime = null;
        runtime.unload();
    }

    /* ------------------------------------------------------------- install ------------------------------------------------------------- */

    /** Reads and validates an .eaf file without installing it (for the install preview). */
    public EafPlugin preview(File file) {
        return EafPlugin.parse(readFile(file));
    }

    public EafPlugin preview(Uri uri) {
        try (InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
            return EafPlugin.parse(readStream(in));
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("не удалось прочитать файл");
        }
    }

    public boolean isInstalled(String id) {
        return plugins.containsKey(id);
    }

    /** Installs (or updates) a parsed plugin and enables it. */
    public EafPlugin install(EafPlugin parsed) {
        final EafPlugin old = plugins.get(parsed.id);
        if (old != null) {
            unload(old);
        }
        final File file = new File(getPluginsDir(), parsed.id + EafPlugin.EXTENSION);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(parsed.source.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalArgumentException("не удалось сохранить плагин");
        }
        parsed.file = file;
        parsed.enabled = true;
        parsed.pinned = old != null && old.pinned;
        parsed.installDate = old != null ? old.installDate : System.currentTimeMillis();
        prefs().edit()
            .putBoolean("enabled_" + parsed.id, true)
            .putLong("date_" + parsed.id, parsed.installDate)
            .apply();
        plugins.put(parsed.id, parsed);
        if (systemEnabled) {
            load(parsed);
        }
        notifyChanged();
        return parsed;
    }

    public void uninstall(EafPlugin plugin) {
        unload(plugin);
        plugins.remove(plugin.id);
        logs.remove(plugin.id);
        if (plugin.file != null) {
            plugin.file.delete();
        }
        prefs().edit()
            .remove("enabled_" + plugin.id)
            .remove("pinned_" + plugin.id)
            .remove("date_" + plugin.id)
            .apply();
        PluginRuntime.prefsFor(plugin).edit().clear().apply();
        notifyChanged();
    }

    private static String readFile(File file) {
        if (file.length() > EafPlugin.MAX_FILE_SIZE) {
            throw new IllegalArgumentException("файл больше 2 МБ");
        }
        try (FileInputStream in = new FileInputStream(file)) {
            return readStream(in);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("не удалось прочитать файл");
        }
    }

    private static String readStream(InputStream in) throws java.io.IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > EafPlugin.MAX_FILE_SIZE) {
                throw new IllegalArgumentException("файл больше 2 МБ");
            }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    /* ---------------------------------------------------------------- hooks ---------------------------------------------------------------- */

    /**
     * Called by SendMessagesHelper before a text message is sent.
     * @return the (possibly changed) text, or null if a plugin cancelled sending
     */
    public String onSendMessage(int account, String text, long dialogId) {
        if (!systemEnabled || sendingFromPlugin || TextUtils.isEmpty(text)) {
            return text;
        }
        String current = text;
        for (EafPlugin plugin : getPlugins()) {
            if (plugin.runtime == null || !plugin.runtime.hasFunction("onSendMessage")) continue;
            try {
                final Object result = plugin.runtime.call("onSendMessage", new PluginRuntime.JsObject("text", current, "dialogId", dialogId, "account", account));
                if (Boolean.FALSE.equals(result)) {
                    return null;
                }
                if (result instanceof CharSequence) {
                    current = result.toString();
                }
            } catch (Exception e) {
                onPluginError(plugin, e.getMessage());
            }
        }
        return current;
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.openedChatChanged) {
            final long dialogId = args.length > 0 && args[0] instanceof Long ? (Long) args[0] : 0;
            final boolean closed = args.length > 2 && Boolean.TRUE.equals(args[2]);
            if (closed) {
                if (openedDialogId == dialogId) openedDialogId = 0;
            } else {
                openedDialogId = dialogId;
                if (systemEnabled) {
                    dispatchChatOpened(account, dialogId);
                }
            }
            return;
        }
        if (id != NotificationCenter.didReceiveNewMessages || !systemEnabled) {
            return;
        }
        if (args.length > 2 && Boolean.TRUE.equals(args[2])) {
            return; // scheduled messages
        }
        if (args.length > 3 && args[3] instanceof Integer && (Integer) args[3] != 0) {
            return; // quick replies, welcome messages, etc.
        }
        if (args.length < 2 || !(args[1] instanceof ArrayList)) {
            return;
        }
        boolean hasListeners = false;
        for (EafPlugin plugin : plugins.values()) {
            if (plugin.runtime != null && plugin.runtime.hasFunction("onMessageReceived")) {
                hasListeners = true;
                break;
            }
        }
        if (!hasListeners) {
            return;
        }
        final ArrayList<?> messages = (ArrayList<?>) args[1];
        for (Object o : messages) {
            if (!(o instanceof MessageObject)) continue;
            final MessageObject message = (MessageObject) o;
            final String text = message.messageText == null ? "" : message.messageText.toString();
            final PluginRuntime.JsObject jsMessage = new PluginRuntime.JsObject(
                "id", message.getId(),
                "dialogId", message.getDialogId(),
                "fromId", message.getFromChatId(),
                "text", text,
                "out", message.isOut(),
                "date", message.messageOwner != null ? message.messageOwner.date : 0,
                "account", account
            );
            for (EafPlugin plugin : getPlugins()) {
                if (plugin.runtime == null || !plugin.runtime.hasFunction("onMessageReceived")) continue;
                try {
                    plugin.runtime.call("onMessageReceived", jsMessage);
                } catch (Exception e) {
                    onPluginError(plugin, e.getMessage());
                }
            }
        }
    }

    private void dispatchChatOpened(int account, long dialogId) {
        PluginRuntime.JsObject info = null;
        for (EafPlugin plugin : getPlugins()) {
            if (plugin.runtime == null || !plugin.runtime.hasFunction("onChatOpened")) continue;
            if (info == null) {
                info = new PluginRuntime.JsObject("dialogId", dialogId, "account", account);
            }
            try {
                plugin.runtime.call("onChatOpened", info);
            } catch (Exception e) {
                onPluginError(plugin, e.getMessage());
            }
        }
    }

    void onPluginError(EafPlugin plugin, String error) {
        plugin.error = error;
        appendLog(plugin, "Ошибка: " + error);
        notifyChanged();
    }

    /* -------------------------------------------------------------- settings -------------------------------------------------------------- */

    public ArrayList<PluginRuntime.SettingItem> getSettingItems(EafPlugin plugin) {
        if (plugin.runtime == null) return new ArrayList<>();
        try {
            return plugin.runtime.getSettingItems();
        } catch (Exception e) {
            onPluginError(plugin, e.getMessage());
            return new ArrayList<>();
        }
    }

    public void onSettingButton(EafPlugin plugin, PluginRuntime.SettingItem item) {
        if (plugin.runtime == null || item.onClick == null) return;
        try {
            plugin.runtime.callFunction(item.onClick, 1000);
        } catch (Exception e) {
            onPluginError(plugin, e.getMessage());
        }
    }

    /** Typed value: Boolean, Double or String; null if not set. */
    public Object getSetting(EafPlugin plugin, String key) {
        final String raw = PluginRuntime.prefsFor(plugin).getString(key, null);
        if (raw == null || raw.length() < 2) return null;
        final String value = raw.substring(2);
        switch (raw.charAt(0)) {
            case 'b': return Boolean.parseBoolean(value);
            case 'n':
                try {
                    return Double.parseDouble(value);
                } catch (NumberFormatException e) {
                    return null;
                }
            default: return value;
        }
    }

    public void putSetting(EafPlugin plugin, String key, Object value) {
        final SharedPreferences.Editor editor = PluginRuntime.prefsFor(plugin).edit();
        if (value == null) {
            editor.remove(key);
        } else if (value instanceof Boolean) {
            editor.putString(key, "b:" + value);
        } else if (value instanceof Number) {
            editor.putString(key, "n:" + ((Number) value).doubleValue());
        } else {
            editor.putString(key, "s:" + value);
        }
        editor.apply();
        if (plugin.runtime != null && plugin.runtime.hasFunction("onSettingChanged")) {
            try {
                plugin.runtime.call("onSettingChanged", key, value instanceof Number ? ((Number) value).doubleValue() : value);
            } catch (Exception e) {
                onPluginError(plugin, e.getMessage());
            }
        }
    }

    /* ---------------------------------------------------------------- logs ---------------------------------------------------------------- */

    void appendLog(EafPlugin plugin, String line) {
        FileLog.d("[plugin " + plugin.id + "] " + line);
        ArrayList<String> list = logs.get(plugin.id);
        if (list == null) {
            logs.put(plugin.id, list = new ArrayList<>());
        }
        list.add(line);
        if (list.size() > 200) {
            list.remove(0);
        }
    }

    public ArrayList<String> getLogs(EafPlugin plugin) {
        final ArrayList<String> list = logs.get(plugin.id);
        return list == null ? new ArrayList<>() : new ArrayList<>(list);
    }

    private void notifyChanged() {
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.alightGramPluginsChanged));
    }

    public static void showError(String text) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                BulletinFactory.global().createSimpleBulletin(R.raw.error, text).show();
            } catch (Exception ignore) {
            }
        });
    }
}
