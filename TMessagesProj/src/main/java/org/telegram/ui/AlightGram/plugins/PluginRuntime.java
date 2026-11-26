package org.telegram.ui.AlightGram.plugins;

import android.content.SharedPreferences;
import android.text.TextUtils;
import android.widget.Toast;

import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;

/**
 * Sandboxed JavaScript runtime of one .eaf plugin (Mozilla Rhino, interpreted mode).
 *
 * Sandbox:
 *  - no access to Java classes (safe standard objects + a ClassShutter that hides every class);
 *  - every call into the plugin has a time limit — an endless loop can't freeze the app;
 *  - the plugin only sees the global {@code AlightGram} object (and {@code console}).
 */
class PluginRuntime {

    private static final long LOAD_TIME_LIMIT_MS = 3000;
    private static final long CALL_TIME_LIMIT_MS = 1000;

    private static final SandboxContextFactory FACTORY = new SandboxContextFactory();

    private static class TimedContext extends Context {
        long deadline;

        TimedContext(ContextFactory factory) {
            super(factory);
        }
    }

    private static class SandboxContextFactory extends ContextFactory {
        @Override
        protected Context makeContext() {
            final TimedContext cx = new TimedContext(this);
            cx.setOptimizationLevel(-1); // interpreted mode: required on Android, enables instruction counting
            cx.setLanguageVersion(Context.VERSION_ES6);
            cx.setInstructionObserverThreshold(5000);
            cx.setClassShutter(fullClassName -> false);
            return cx;
        }

        @Override
        protected void observeInstructionCount(Context cx, int instructionCount) {
            if (cx instanceof TimedContext && System.currentTimeMillis() > ((TimedContext) cx).deadline) {
                throw new Error("plugin took too long");
            }
        }
    }

    final EafPlugin plugin;
    private ScriptableObject scope;
    private final ArrayList<Runnable> timers = new ArrayList<>();
    private int timerIds;

    PluginRuntime(EafPlugin plugin) {
        this.plugin = plugin;
    }

    private Context enter(long limitMs) {
        final Context cx = FACTORY.enterContext();
        if (cx instanceof TimedContext) {
            ((TimedContext) cx).deadline = System.currentTimeMillis() + limitMs;
        }
        return cx;
    }

    /** Runs the script and its onLoad(). Throws with a readable message on failure. */
    synchronized void load() {
        final Context cx = enter(LOAD_TIME_LIMIT_MS);
        try {
            scope = cx.initSafeStandardObjects();
            installApi(cx, scope);
            cx.evaluateString(scope, plugin.source, plugin.id + ".eaf", 1, null);
        } catch (RhinoException e) {
            throw new RuntimeException(describe(e));
        } catch (Error e) {
            throw new RuntimeException("плагин выполнялся слишком долго");
        } finally {
            Context.exit();
        }
        callTimed("onLoad", LOAD_TIME_LIMIT_MS);
    }

    synchronized void unload() {
        try {
            callTimed("onUnload", CALL_TIME_LIMIT_MS);
        } catch (Exception e) {
            FileLog.e(e);
        }
        for (Runnable r : timers) {
            AndroidUtilities.cancelRunOnUIThread(r);
        }
        timers.clear();
        scope = null;
    }

    synchronized boolean hasFunction(String name) {
        return scope != null && ScriptableObject.getProperty(scope, name) instanceof Function;
    }

    /** Calls a top-level plugin function if it exists. Returns the JS result (or null if there is no such function). */
    synchronized Object callTimed(String name, long limitMs, Object... args) {
        if (scope == null) {
            return null;
        }
        final Object fn = ScriptableObject.getProperty(scope, name);
        if (!(fn instanceof Function)) {
            return null;
        }
        return callFunction((Function) fn, limitMs, args);
    }

    Object call(String name, Object... args) {
        return callTimed(name, CALL_TIME_LIMIT_MS, args);
    }

    synchronized Object callFunction(Function fn, long limitMs, Object... args) {
        if (scope == null) {
            return null;
        }
        final Context cx = enter(limitMs);
        try {
            final Object[] jsArgs = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                jsArgs[i] = toJs(cx, args[i]);
            }
            return fn.call(cx, scope, scope, jsArgs);
        } catch (RhinoException e) {
            throw new RuntimeException(describe(e));
        } catch (Error e) {
            throw new RuntimeException("плагин выполнялся слишком долго");
        } finally {
            Context.exit();
        }
    }

    /** Java Map-like description → JS object. Supports String/Number/Boolean/null and Object[] pairs {key, value, key, value...}. */
    private Object toJs(Context cx, Object value) {
        if (value instanceof JsObject) {
            final Scriptable obj = cx.newObject(scope);
            final Object[] kv = ((JsObject) value).pairs;
            for (int i = 0; i + 1 < kv.length; i += 2) {
                ScriptableObject.putProperty(obj, (String) kv[i], toJs(cx, kv[i + 1]));
            }
            return obj;
        }
        if (value instanceof Long) return ((Long) value).doubleValue();
        if (value instanceof Integer) return ((Integer) value).doubleValue();
        return value;
    }

    /** Simple holder to build JS objects: new JsObject("text", text, "dialogId", id). */
    static class JsObject {
        final Object[] pairs;

        JsObject(Object... pairs) {
            this.pairs = pairs;
        }
    }

    private static String describe(RhinoException e) {
        final String details = e.details();
        return (TextUtils.isEmpty(details) ? e.getClass().getSimpleName() : details) + (e.lineNumber() > 0 ? " (строка " + e.lineNumber() + ")" : "");
    }

    /* ------------------------------------------------------------------ API ------------------------------------------------------------------ */

    private abstract class ApiFunction extends BaseFunction {
        ApiFunction(Scriptable scope) {
            setParentScope(scope);
            setPrototype(ScriptableObject.getFunctionPrototype(scope));
        }

        @Override
        public abstract Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args);
    }

    private static String arg(Object[] args, int i) {
        if (args.length <= i || args[i] == null || args[i] instanceof Undefined) return "";
        return Context.toString(args[i]);
    }

    private void define(Scriptable target, String name, ApiFunction fn) {
        ScriptableObject.putProperty(target, name, fn);
    }

    private void installApi(Context cx, ScriptableObject scope) {
        final Scriptable api = cx.newObject(scope);

        ScriptableObject.putProperty(api, "appVersion", BuildVars.BUILD_VERSION_STRING);
        final Scriptable info = cx.newObject(scope);
        ScriptableObject.putProperty(info, "id", plugin.id);
        ScriptableObject.putProperty(info, "name", plugin.name);
        ScriptableObject.putProperty(info, "version", plugin.version);
        ScriptableObject.putProperty(api, "plugin", info);

        final ApiFunction log = new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                final StringBuilder sb = new StringBuilder();
                for (Object a : args) {
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(Context.toString(a));
                }
                PluginManager.getInstance().appendLog(plugin, sb.toString());
                return Undefined.instance;
            }
        };
        define(api, "log", log);

        define(api, "toast", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                final String text = arg(args, 0);
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        BulletinFactory.global().createSimpleBulletin(R.raw.info, text).show();
                    } catch (Exception e) {
                        Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_SHORT).show();
                    }
                });
                return Undefined.instance;
            }
        });

        define(api, "copy", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                final String text = arg(args, 0);
                AndroidUtilities.runOnUIThread(() -> AndroidUtilities.addToClipboard(text));
                return Undefined.instance;
            }
        });

        define(api, "openUrl", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                final String url = arg(args, 0);
                if (url.startsWith("https://") || url.startsWith("http://") || url.startsWith("tg://")) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (LaunchActivity.instance != null) {
                            Browser.openUrl(LaunchActivity.instance, url);
                        }
                    });
                }
                return Undefined.instance;
            }
        });

        define(api, "me", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                final TLRPC.User user = UserConfig.getInstance(UserConfig.selectedAccount).getCurrentUser();
                if (user == null) return null;
                final Scriptable me = cx.newObject(scope);
                ScriptableObject.putProperty(me, "id", (double) user.id);
                ScriptableObject.putProperty(me, "firstName", user.first_name == null ? "" : user.first_name);
                ScriptableObject.putProperty(me, "lastName", user.last_name == null ? "" : user.last_name);
                final String username = UserObject.getPublicUsername(user);
                ScriptableObject.putProperty(me, "username", username == null ? "" : username);
                ScriptableObject.putProperty(me, "premium", user.premium);
                return me;
            }
        });

        define(api, "sendMessage", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 2) return false;
                final long dialogId = (long) Context.toNumber(args[0]);
                final String text = arg(args, 1);
                if (dialogId == 0 || TextUtils.isEmpty(text)) return false;
                final int account = UserConfig.selectedAccount;
                AndroidUtilities.runOnUIThread(() -> {
                    PluginManager.sendingFromPlugin = true;
                    try {
                        SendMessagesHelper.getInstance(account).sendMessage(SendMessagesHelper.SendMessageParams.of(text, dialogId));
                    } finally {
                        PluginManager.sendingFromPlugin = false;
                    }
                });
                return true;
            }
        });

        define(api, "getSetting", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                final Object value = PluginManager.getInstance().getSetting(plugin, arg(args, 0));
                if (value == null) {
                    return args.length > 1 ? args[1] : Undefined.instance;
                }
                return value;
            }
        });

        define(api, "setSetting", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                final String key = arg(args, 0);
                if (TextUtils.isEmpty(key)) return false;
                final Object value = args.length > 1 ? args[1] : null;
                if (value instanceof Boolean) {
                    PluginManager.getInstance().putSetting(plugin, key, value);
                } else if (value instanceof Number) {
                    PluginManager.getInstance().putSetting(plugin, key, ((Number) value).doubleValue());
                } else if (value == null || value instanceof Undefined) {
                    PluginManager.getInstance().putSetting(plugin, key, null);
                } else {
                    PluginManager.getInstance().putSetting(plugin, key, Context.toString(value));
                }
                return true;
            }
        });

        define(api, "setTimeout", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 1 || !(args[0] instanceof Function)) return -1;
                final Function fn = (Function) args[0];
                final long delay = args.length > 1 ? Math.max(0, (long) Context.toNumber(args[1])) : 0;
                final int id = ++timerIds;
                final Runnable[] holder = new Runnable[1];
                holder[0] = () -> {
                    timers.remove(holder[0]);
                    if (PluginRuntime.this.scope == null) return;
                    try {
                        callFunction(fn, CALL_TIME_LIMIT_MS);
                    } catch (Exception e) {
                        PluginManager.getInstance().onPluginError(plugin, e.getMessage());
                    }
                };
                timers.add(holder[0]);
                AndroidUtilities.runOnUIThread(holder[0], delay);
                return id;
            }
        });

        define(api, "getActiveChatId", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                return (double) PluginManager.getInstance().getOpenedDialogId();
            }
        });

        define(api, "alert", new ApiFunction(scope) {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                final String title = args.length > 1 ? arg(args, 0) : plugin.name;
                final String message = arg(args, args.length > 1 ? 1 : 0);
                AndroidUtilities.runOnUIThread(() -> {
                    final org.telegram.ui.LaunchActivity activity = LaunchActivity.instance;
                    if (activity == null || activity.isFinishing()) return;
                    try {
                        new org.telegram.ui.ActionBar.AlertDialog.Builder(activity)
                            .setTitle(title)
                            .setMessage(message)
                            .setPositiveButton("OK", null)
                            .show();
                    } catch (Exception e) {
                        FileLog.e(e);
                    }
                });
                return Undefined.instance;
            }
        });

        ScriptableObject.putProperty(scope, "AlightGram", api);

        final Scriptable console = cx.newObject(scope);
        define(console, "log", log);
        ScriptableObject.putProperty(scope, "console", console);
    }

    /** Reads plugin settings declared by getSettings(). */
    public static class SettingItem {
        public String type;
        public String key;
        public String title;
        public String subtitle;
        public Object defaultValue;
        Function onClick;
    }

    synchronized ArrayList<SettingItem> getSettingItems() {
        final ArrayList<SettingItem> result = new ArrayList<>();
        final Object array = call("getSettings");
        if (!(array instanceof Scriptable)) {
            return result;
        }
        final Scriptable list = (Scriptable) array;
        final Object lengthObj = ScriptableObject.getProperty(list, "length");
        final int length = lengthObj instanceof Number ? Math.min(100, ((Number) lengthObj).intValue()) : 0;
        for (int i = 0; i < length; i++) {
            final Object itemObj = ScriptableObject.getProperty(list, i);
            if (!(itemObj instanceof Scriptable)) continue;
            final Scriptable obj = (Scriptable) itemObj;
            final SettingItem item = new SettingItem();
            item.type = str(obj, "type");
            item.key = str(obj, "key");
            item.title = str(obj, "title");
            item.subtitle = str(obj, "subtitle");
            final Object def = ScriptableObject.getProperty(obj, "default");
            item.defaultValue = def == Scriptable.NOT_FOUND || def instanceof Undefined ? null : def;
            final Object onClick = ScriptableObject.getProperty(obj, "onClick");
            item.onClick = onClick instanceof Function ? (Function) onClick : null;
            if (!TextUtils.isEmpty(item.type)) {
                result.add(item);
            }
        }
        return result;
    }

    private static String str(Scriptable obj, String name) {
        final Object v = ScriptableObject.getProperty(obj, name);
        if (v == Scriptable.NOT_FOUND || v == null || v instanceof Undefined) return null;
        return Context.toString(v);
    }

    static SharedPreferences prefsFor(EafPlugin plugin) {
        return ApplicationLoader.applicationContext.getSharedPreferences("alightgram_plugin_" + plugin.id, android.content.Context.MODE_PRIVATE);
    }
}
