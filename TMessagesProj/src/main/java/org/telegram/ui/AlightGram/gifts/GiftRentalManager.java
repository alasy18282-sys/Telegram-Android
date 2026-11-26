package org.telegram.ui.AlightGram.gifts;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.tgnet.tl.TL_stars;

/**
 * AlightGram: rent listings of the user's own NFT (unique) gifts.
 *
 * Telegram's API has no gift rental, so a listing is stored by AlightGram itself.
 * Everything that has to reach other people (publishing a listing, finding renters,
 * paying, handing the gift over and taking it back) goes through {@link Backend}.
 * The default backend only keeps listings on this device — plug in the AlightGram
 * server here with {@link #setBackend(Backend)}.
 */
public class GiftRentalManager {

    public static final int MAX_DAYS = 365;

    public static class Listing {
        public final String giftKey;
        /** Stars per day. */
        public final long pricePerDay;
        public final int days;
        public final long createdAt;

        public Listing(String giftKey, long pricePerDay, int days, long createdAt) {
            this.giftKey = giftKey;
            this.pricePerDay = pricePerDay;
            this.days = days;
            this.createdAt = createdAt;
        }

        public long getTotal() {
            return pricePerDay * days;
        }
    }

    /** Where listings are published. Callbacks receive null on success or an error text. */
    public interface Backend {
        void publish(Listing listing, ResultCallback callback);
        void remove(String giftKey, ResultCallback callback);
    }

    public interface ResultCallback {
        void onResult(String error);
    }

    /** Default: listings live only on this device. */
    private static class LocalBackend implements Backend {
        @Override
        public void publish(Listing listing, ResultCallback callback) {
            AndroidUtilities.runOnUIThread(() -> callback.onResult(null));
        }

        @Override
        public void remove(String giftKey, ResultCallback callback) {
            AndroidUtilities.runOnUIThread(() -> callback.onResult(null));
        }
    }

    private static volatile GiftRentalManager instance;

    public static GiftRentalManager getInstance() {
        if (instance == null) {
            synchronized (GiftRentalManager.class) {
                if (instance == null) instance = new GiftRentalManager();
            }
        }
        return instance;
    }

    private Backend backend = new LocalBackend();

    public void setBackend(Backend backend) {
        this.backend = backend == null ? new LocalBackend() : backend;
    }

    private SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("alightgram_gift_rent", Context.MODE_PRIVATE);
    }

    /** Stable key of a unique gift: its slug (e.g. "PlushPepe-123"), or the id. */
    public static String keyOf(TL_stars.StarGift gift) {
        if (gift == null) return null;
        if (gift instanceof TL_stars.TL_starGiftUnique && !TextUtils.isEmpty(((TL_stars.TL_starGiftUnique) gift).slug)) {
            return ((TL_stars.TL_starGiftUnique) gift).slug;
        }
        return "id_" + gift.id;
    }

    public Listing getListing(TL_stars.StarGift gift) {
        final String key = keyOf(gift);
        if (key == null) return null;
        final String raw = prefs().getString(key, null);
        if (raw == null) return null;
        try {
            final String[] parts = raw.split("\\|");
            return new Listing(key, Long.parseLong(parts[0]), Integer.parseInt(parts[1]), Long.parseLong(parts[2]));
        } catch (Exception e) {
            return null;
        }
    }

    public void list(TL_stars.StarGift gift, long pricePerDay, int days, ResultCallback callback) {
        final String key = keyOf(gift);
        final Listing listing = new Listing(key, pricePerDay, Math.max(1, Math.min(MAX_DAYS, days)), System.currentTimeMillis());
        backend.publish(listing, error -> {
            if (error == null) {
                prefs().edit().putString(key, listing.pricePerDay + "|" + listing.days + "|" + listing.createdAt).apply();
            }
            callback.onResult(error);
        });
    }

    public void unlist(TL_stars.StarGift gift, ResultCallback callback) {
        final String key = keyOf(gift);
        backend.remove(key, error -> {
            if (error == null) {
                prefs().edit().remove(key).apply();
            }
            callback.onResult(error);
        });
    }
}
