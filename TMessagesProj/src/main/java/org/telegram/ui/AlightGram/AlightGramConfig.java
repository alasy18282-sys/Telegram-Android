package org.telegram.ui.AlightGram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

/**
 * AlightGram settings ("Настройки AlightGram" → "Внешний вид").
 * Every setter saves the value and posts {@link NotificationCenter#alightGramSettingsChanged},
 * so open screens update immediately — no app restart needed.
 */
public class AlightGramConfig {

    /** Avatar rounding slider: 0 = square, AVATAR_CORNERS_MAX = circle (stock Telegram). */
    public static final int AVATAR_CORNERS_MAX = 28;

    public static final int SNOW_COUNT_MIN = 5;
    public static final int SNOW_COUNT_MAX = 80;
    /** Speed / size sliders: 0 = standard ... SNOW_LEVEL_MAX = fast / big. */
    public static final int SNOW_LEVEL_MAX = 4;

    public static final int TITLE_APP_NAME = 0;
    public static final int TITLE_USERNAME = 1;
    public static final int TITLE_NAME = 2;

    public static final String APP_NAME = "AlightGram";

    public static int avatarCorners = AVATAR_CORNERS_MAX;

    public static boolean forceSnow = false;
    public static int snowCount = 40;
    public static int snowSpeed = 0;
    public static int snowSize = 0;

    public static boolean hideStatus = false;
    public static boolean centerTitle = false;
    public static boolean hideStories = false;
    public static boolean hideSearch = false;
    public static int titleMode = TITLE_APP_NAME;

    private static boolean loaded;

    static {
        load();
    }

    private static SharedPreferences prefs() {
        final Context context = ApplicationLoader.applicationContext;
        return context == null ? null : context.getSharedPreferences("alightgram_config", Context.MODE_PRIVATE);
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        final SharedPreferences p = prefs();
        if (p == null) {
            return;
        }
        avatarCorners = clamp(p.getInt("avatarCorners", AVATAR_CORNERS_MAX), 0, AVATAR_CORNERS_MAX);
        forceSnow = p.getBoolean("forceSnow", false);
        snowCount = clamp(p.getInt("snowCount", 40), SNOW_COUNT_MIN, SNOW_COUNT_MAX);
        snowSpeed = clamp(p.getInt("snowSpeed", 0), 0, SNOW_LEVEL_MAX);
        snowSize = clamp(p.getInt("snowSize", 0), 0, SNOW_LEVEL_MAX);
        hideStatus = p.getBoolean("hideStatus", false);
        centerTitle = p.getBoolean("centerTitle", false);
        hideStories = p.getBoolean("hideStories", false);
        hideSearch = p.getBoolean("hideSearch", false);
        titleMode = clamp(p.getInt("titleMode", TITLE_APP_NAME), TITLE_APP_NAME, TITLE_NAME);
        loaded = true;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static void putInt(String key, int value) {
        final SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(key, value).apply();
        notifyChanged();
    }

    private static void putBoolean(String key, boolean value) {
        final SharedPreferences p = prefs();
        if (p != null) p.edit().putBoolean(key, value).apply();
        notifyChanged();
    }

    private static void notifyChanged() {
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.alightGramSettingsChanged));
    }

    /* ---------- setters ---------- */

    public static void setAvatarCorners(int value) {
        avatarCorners = clamp(value, 0, AVATAR_CORNERS_MAX);
        putInt("avatarCorners", avatarCorners);
        // redraw avatars in every open screen (debounced: the slider reports every step)
        AndroidUtilities.cancelRunOnUIThread(refreshAvatarsRunnable);
        AndroidUtilities.runOnUIThread(refreshAvatarsRunnable, 250);
    }

    private static final Runnable refreshAvatarsRunnable = () -> {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.updateInterfaces, org.telegram.messenger.MessagesController.UPDATE_MASK_AVATAR);
            }
        }
    };

    public static void setForceSnow(boolean value) {
        forceSnow = value;
        putBoolean("forceSnow", value);
    }

    public static void setSnowCount(int value) {
        snowCount = clamp(value, SNOW_COUNT_MIN, SNOW_COUNT_MAX);
        putInt("snowCount", snowCount);
    }

    public static void setSnowSpeed(int value) {
        snowSpeed = clamp(value, 0, SNOW_LEVEL_MAX);
        putInt("snowSpeed", snowSpeed);
    }

    public static void setSnowSize(int value) {
        snowSize = clamp(value, 0, SNOW_LEVEL_MAX);
        putInt("snowSize", snowSize);
    }

    public static void setHideStatus(boolean value) {
        hideStatus = value;
        putBoolean("hideStatus", value);
    }

    public static void setCenterTitle(boolean value) {
        centerTitle = value;
        putBoolean("centerTitle", value);
    }

    public static void setHideStories(boolean value) {
        hideStories = value;
        putBoolean("hideStories", value);
        // refresh story rings, story bars and profiles everywhere
        AndroidUtilities.runOnUIThread(() -> {
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                if (UserConfig.getInstance(a).isClientActivated()) {
                    NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.storiesUpdated);
                    NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.updateInterfaces, org.telegram.messenger.MessagesController.UPDATE_MASK_AVATAR);
                }
            }
        });
    }

    public static void setHideSearch(boolean value) {
        hideSearch = value;
        putBoolean("hideSearch", value);
    }

    public static void setTitleMode(int value) {
        titleMode = clamp(value, TITLE_APP_NAME, TITLE_NAME);
        putInt("titleMode", titleMode);
    }

    /* ---------- helpers used by the hooks ---------- */

    /** 1 = circle (stock), 0 = square. Applied to every avatar in the app. */
    public static float getAvatarRoundFactor() {
        return avatarCorners / (float) AVATAR_CORNERS_MAX;
    }

    /** Scales an avatar corner radius requested by Telegram code (size = avatar side in px). */
    public static float applyAvatarRadius(float requestedRadius, float size) {
        final float f = getAvatarRoundFactor();
        if (f >= 1f) {
            return requestedRadius;
        }
        return Math.min(requestedRadius, size / 2f) * f;
    }

    public static boolean isSnowEnabled() {
        return forceSnow;
    }

    /** viewType 0 = top panels, 1 = chat background (Telegram uses 3x more flakes there). */
    public static int getSnowMaxCount(int viewType) {
        return viewType == 0 ? snowCount : snowCount * 3;
    }

    public static float getSnowSpeedMultiplier() {
        return 1f + snowSpeed * 0.375f; // up to 2.5x
    }

    public static float getSnowSizeMultiplier() {
        return 1f + snowSize * 0.25f; // up to 2x
    }

    /** Title text for the main chat list. */
    public static CharSequence getTitleText(int account) {
        final TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        if (titleMode == TITLE_USERNAME && user != null) {
            final String username = UserObject.getPublicUsername(user);
            if (!TextUtils.isEmpty(username)) {
                return "@" + username;
            }
        } else if (titleMode == TITLE_NAME && user != null) {
            final String name = UserObject.getUserName(user);
            if (!TextUtils.isEmpty(name)) {
                return name;
            }
        }
        return APP_NAME;
    }
}
