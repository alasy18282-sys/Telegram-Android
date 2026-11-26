package org.telegram.ui.AlightGram.deleted;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;

import androidx.collection.LongSparseArray;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.Components.ColoredImageSpan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/**
 * AlightGram: "Удалённые сообщения".
 *
 * When someone deletes messages, Telegram receives updateDeleteMessages / updateDeleteChannelMessages.
 * With the setting on, MessagesController hands those ids to {@link #keep} instead of deleting the messages:
 * they stay in the local database and in open chats, and are drawn semi-transparent with a trash icon next to the time.
 *
 * Ids are stored per account: key 0 = private chats and basic groups (ids are unique per account there),
 * key -channelId = channels and supergroups.
 */
public class DeletedMessages {

    /** Opacity of a deleted message. */
    public static final float ALPHA = 0.5f;

    /** Trash icon colour presets. 0 = same colour as the time. */
    public static final int[] COLORS = {
        0,
        0xFFFF453A, // red
        0xFFFF9F0A, // orange
        0xFFFFD60A, // yellow
        0xFF32D74B, // green
        0xFF64D2FF, // light blue
        0xFF0A84FF, // blue
        0xFFBF5AF2, // purple
        0xFFFF375F, // pink
    };

    private static final DeletedMessages[] instances = new DeletedMessages[UserConfig.MAX_ACCOUNT_COUNT];

    public static DeletedMessages getInstance(int account) {
        DeletedMessages local = instances[account];
        if (local == null) {
            synchronized (DeletedMessages.class) {
                local = instances[account];
                if (local == null) {
                    instances[account] = local = new DeletedMessages(account);
                }
            }
        }
        return local;
    }

    /* ---------------------------------------------------------------- settings ---------------------------------------------------------------- */

    private static SharedPreferences settings() {
        return ApplicationLoader.applicationContext.getSharedPreferences("alightgram_deleted_settings", Context.MODE_PRIVATE);
    }

    private static Boolean enabledCache;
    private static Integer colorIndexCache;

    public static boolean isEnabled() {
        if (enabledCache == null) enabledCache = settings().getBoolean("enabled", true);
        return enabledCache;
    }

    public static void setEnabled(boolean enabled) {
        enabledCache = enabled;
        settings().edit().putBoolean("enabled", enabled).apply();
    }

    public static int getColorIndex() {
        if (colorIndexCache == null) colorIndexCache = Math.max(0, Math.min(COLORS.length - 1, settings().getInt("trash_color", 1)));
        return colorIndexCache;
    }

    public static void setColorIndex(int index) {
        colorIndexCache = index;
        settings().edit().putInt("trash_color", index).apply();
        AndroidUtilities.runOnUIThread(() -> {
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                if (UserConfig.getInstance(a).isClientActivated()) {
                    NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.alightGramMessagesDeleted, null, null);
                }
            }
        });
    }

    /* ---------------------------------------------------------------- storage ---------------------------------------------------------------- */

    private final int account;
    private final HashMap<Long, HashSet<Integer>> ids = new HashMap<>();
    private boolean loaded;

    private DeletedMessages(int account) {
        this.account = account;
    }

    private SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("alightgram_deleted_" + account, Context.MODE_PRIVATE);
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        for (java.util.Map.Entry<String, ?> e : prefs().getAll().entrySet()) {
            try {
                final long key = Long.parseLong(e.getKey());
                final HashSet<Integer> set = new HashSet<>();
                for (String s : TextUtils.split(String.valueOf(e.getValue()), ",")) {
                    if (!s.isEmpty()) set.add(Integer.parseInt(s));
                }
                ids.put(key, set);
            } catch (Exception ignore) {
            }
        }
    }

    public static long keyOf(MessageObject message) {
        if (message == null || message.messageOwner == null || message.messageOwner.peer_id == null) return 0;
        final long channelId = message.messageOwner.peer_id.channel_id;
        return channelId != 0 ? -channelId : 0;
    }

    public synchronized boolean contains(long key, int id) {
        load();
        final HashSet<Integer> set = ids.get(key);
        return set != null && set.contains(id);
    }

    /** true → draw the message as deleted. */
    public static boolean isDeleted(MessageObject message) {
        if (message == null) return false;
        if (message.alightDeletedPreview) return true;
        if (message.scheduled || message.getId() <= 0 || message.messageOwner == null) return false;
        return getInstance(message.currentAccount).contains(keyOf(message), message.getId());
    }

    /**
     * Called by MessagesController with the ids from deletion updates (key → ids, see the class comment).
     * The messages are kept; open chats are told to redraw them as deleted.
     */
    public void keep(LongSparseArray<ArrayList<Integer>> deleted) {
        synchronized (this) {
            load();
            final SharedPreferences.Editor editor = prefs().edit();
            for (int i = 0; i < deleted.size(); i++) {
                final long key = deleted.keyAt(i);
                HashSet<Integer> set = ids.get(key);
                if (set == null) ids.put(key, set = new HashSet<>());
                set.addAll(deleted.valueAt(i));
                editor.putString(Long.toString(key), TextUtils.join(",", set));
            }
            editor.apply();
        }
        AndroidUtilities.runOnUIThread(() -> {
            for (int i = 0; i < deleted.size(); i++) {
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.alightGramMessagesDeleted, deleted.keyAt(i), deleted.valueAt(i));
            }
        });
    }

    /* ---------------------------------------------------------------- drawing ---------------------------------------------------------------- */

    /** Trash icon for the time string: "🗑 12:30". */
    public static CharSequence trashSpan() {
        final SpannableString s = new SpannableString("d");
        final ColoredImageSpan span = new ColoredImageSpan(R.drawable.msg_delete);
        span.setSize(dp(14));
        span.setTranslateY(dp(1));
        final int color = COLORS[getColorIndex()];
        if (color != 0) {
            span.setOverrideColor(color);
        }
        s.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }
}
