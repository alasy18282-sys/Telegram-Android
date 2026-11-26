package org.telegram.ui.AlightGram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/** Preview widgets for the AlightGram "Внешний вид" screen. */
public class AlightGramPreviewViews {

    /** Card with a fake chat row: shows how avatars look with the current rounding. */
    public static class AvatarPreview extends View {

        private final Theme.ResourcesProvider resourcesProvider;
        private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint avatarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        public AvatarPreview(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            this.resourcesProvider = resourcesProvider;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(dp(1));
            dotStrokePaint.setStyle(Paint.Style.STROKE);
            dotStrokePaint.setStrokeWidth(dp(2.5f));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(112), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int bg = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
            final int text = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            final int gray = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);

            cardPaint.setColor(ColorUtils.blendARGB(bg, text, 0.04f));
            strokePaint.setColor(ColorUtils.setAlphaComponent(gray, 0x40));
            avatarPaint.setColor(ColorUtils.setAlphaComponent(gray, 0x55));
            linePaint.setColor(ColorUtils.setAlphaComponent(gray, 0x45));
            dotPaint.setColor(Theme.getColor(Theme.key_chats_onlineCircle, resourcesProvider));
            dotStrokePaint.setColor(cardPaint.getColor());

            rect.set(dp(21), dp(10), getWidth() - dp(21), getHeight() - dp(10));
            canvas.drawRoundRect(rect, dp(14), dp(14), cardPaint);
            canvas.drawRoundRect(rect, dp(14), dp(14), strokePaint);

            final float size = dp(56);
            final float ax = rect.left + dp(14);
            final float ay = rect.centerY() - size / 2f;
            final float r = AlightGramConfig.applyAvatarRadius(size / 2f, size);
            rect.set(ax, ay, ax + size, ay + size);
            canvas.drawRoundRect(rect, r, r, avatarPaint);

            // online dot sits on the avatar edge: moves to the corner as the avatar becomes square
            final float inset = r * (1f - (float) Math.sqrt(0.5));
            final float dotR = dp(6);
            final float dx = ax + size - inset - dp(2);
            final float dy = ay + size - inset - dp(2);
            canvas.drawCircle(dx, dy, dotR, dotPaint);
            canvas.drawCircle(dx, dy, dotR + dp(1.25f), dotStrokePaint);

            final float lx = ax + size + dp(16);
            final float right = getWidth() - dp(21) - dp(14);
            final float lh = dp(9);
            final float avail = right - lx;
            rect.set(lx, ay + dp(5), lx + avail * 0.55f, ay + dp(5) + lh);
            canvas.drawRoundRect(rect, lh / 2, lh / 2, linePaint);
            rect.set(right - avail * 0.18f, ay + dp(5), right, ay + dp(5) + lh);
            canvas.drawRoundRect(rect, lh / 2, lh / 2, linePaint);
            rect.set(lx, ay + dp(23), lx + avail * 0.72f, ay + dp(23) + lh);
            canvas.drawRoundRect(rect, lh / 2, lh / 2, linePaint);
            rect.set(lx, ay + dp(41), lx + avail * 0.48f, ay + dp(41) + lh);
            canvas.drawRoundRect(rect, lh / 2, lh / 2, linePaint);
        }
    }

    /**
     * Card that looks like the chat list header: title text + the user's premium status
     * (emoji status, or the premium star) + the "more" button.
     */
    public static class TitlePreview extends View {

        private final int currentAccount;
        private final Theme.ResourcesProvider resourcesProvider;
        private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable statusDrawable;
        private final Drawable moreDrawable;
        private Drawable premiumStar;
        private boolean hasStatus;

        public TitlePreview(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            this.currentAccount = currentAccount;
            this.resourcesProvider = resourcesProvider;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(dp(1));
            titlePaint.setTypeface(AndroidUtilities.bold());
            titlePaint.setTextSize(dp(20));
            statusDrawable = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(this, dp(26));
            statusDrawable.center = true;
            moreDrawable = context.getResources().getDrawable(R.drawable.ic_ab_other).mutate();
            updateStatus();
        }

        /** Same logic as the chat list: emoji status if set, otherwise the premium star for Premium users. */
        public void updateStatus() {
            final TLRPC.User user = UserConfig.getInstance(currentAccount).getCurrentUser();
            final Long emojiStatusId = UserObject.getEmojiStatusDocumentId(user);
            if (emojiStatusId != null) {
                statusDrawable.set(emojiStatusId, false);
                hasStatus = true;
            } else if (user != null && MessagesController.getInstance(currentAccount).isPremiumUser(user)) {
                if (premiumStar == null) {
                    premiumStar = getContext().getResources().getDrawable(R.drawable.msg_premium_liststar).mutate();
                    premiumStar = new AnimatedEmojiDrawable.WrapSizeDrawable(premiumStar, dp(18), dp(18));
                }
                premiumStar.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_profile_verifiedBackground, resourcesProvider), PorterDuff.Mode.MULTIPLY));
                statusDrawable.set(premiumStar, false);
                hasStatus = true;
            } else {
                statusDrawable.set((Drawable) null, false);
                hasStatus = false;
            }
            statusDrawable.setColor(Theme.getColor(Theme.key_profile_verifiedBackground, resourcesProvider));
            invalidate();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            statusDrawable.attach();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            statusDrawable.detach();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(84), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int bg = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
            final int text = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            final int gray = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
            cardPaint.setColor(ColorUtils.blendARGB(bg, text, 0.04f));
            strokePaint.setColor(ColorUtils.setAlphaComponent(gray, 0x40));
            titlePaint.setColor(text);

            rect.set(dp(21), dp(10), getWidth() - dp(21), getHeight() - dp(10));
            canvas.drawRoundRect(rect, dp(14), dp(14), cardPaint);
            canvas.drawRoundRect(rect, dp(14), dp(14), strokePaint);

            final int moreSize = dp(24);
            final int moreRight = (int) rect.right - dp(14);
            moreDrawable.setColorFilter(new PorterDuffColorFilter(text, PorterDuff.Mode.MULTIPLY));
            moreDrawable.setBounds(moreRight - moreSize, (int) rect.centerY() - moreSize / 2, moreRight, (int) rect.centerY() + moreSize / 2);
            moreDrawable.draw(canvas);

            final boolean showStatus = hasStatus && !AlightGramConfig.hideStatus;
            final int statusSize = dp(26);
            final float maxTextWidth = rect.width() - dp(28) - moreSize - dp(12) - (showStatus ? statusSize + dp(4) : 0);
            final CharSequence title = TextUtils.ellipsize(AlightGramConfig.getTitleText(currentAccount), titlePaint, maxTextWidth, TextUtils.TruncateAt.END);
            final float textWidth = titlePaint.measureText(title, 0, title.length());
            final float contentWidth = textWidth + (showStatus ? dp(4) + statusSize : 0);

            float x = rect.left + dp(22);
            if (AlightGramConfig.centerTitle) {
                x = Math.max(x, Math.min(rect.centerX() - contentWidth / 2f, moreRight - moreSize - dp(8) - contentWidth));
            }
            final Paint.FontMetrics fm = titlePaint.getFontMetrics();
            final float baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(title, 0, title.length(), x, baseline, titlePaint);

            if (showStatus) {
                final int sx = (int) (x + textWidth + dp(4));
                final int sy = (int) rect.centerY() - statusSize / 2;
                statusDrawable.setBounds(sx, sy, sx + statusSize, sy + statusSize);
                statusDrawable.draw(canvas);
            }
        }
    }

    /** Row with title, gray description and a chevron — opens a sub-screen (used for "Принудительный снег"). */
    public static class ArrowCell extends FrameLayout {

        private final TextView titleView;
        private final TextView subtitleView;
        private final TextView valueView;
        private final ImageView arrowView;

        public ArrowCell(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            setBackground(Theme.getSelectorDrawable(false));

            final LinearLayout textLayout = new LinearLayout(context);
            textLayout.setOrientation(LinearLayout.VERTICAL);

            titleView = new TextView(context);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            textLayout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            subtitleView = new TextView(context);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            subtitleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider));
            subtitleView.setLineSpacing(dp(2), 1f);
            textLayout.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

            addView(textLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.LEFT, 21, 12, 88, 12));

            valueView = new TextView(context);
            valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            valueView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteValueText, resourcesProvider));
            addView(valueView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.RIGHT, 0, 0, 46, 0));

            arrowView = new ImageView(context);
            arrowView.setScaleType(ImageView.ScaleType.CENTER);
            arrowView.setImageResource(R.drawable.msg_arrowright);
            arrowView.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon, resourcesProvider), PorterDuff.Mode.MULTIPLY));
            addView(arrowView, LayoutHelper.createFrame(24, 24, Gravity.CENTER_VERTICAL | Gravity.RIGHT, 0, 0, 16, 0));
        }

        public void set(CharSequence title, CharSequence subtitle, CharSequence value) {
            titleView.setText(title);
            subtitleView.setText(subtitle);
            subtitleView.setVisibility(TextUtils.isEmpty(subtitle) ? GONE : VISIBLE);
            valueView.setText(value);
            valueView.setVisibility(TextUtils.isEmpty(value) ? GONE : VISIBLE);
        }

        public static class Factory extends UItem.UItemFactory<ArrowCell> {
            static { setup(new Factory()); }

            @Override
            public ArrowCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
                return new ArrowCell(context, resourcesProvider);
            }

            @Override
            public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
                ((ArrowCell) view).set(item.text, item.subtext, item.textValue);
            }

            public static UItem of(int id, CharSequence title, CharSequence subtitle, CharSequence value) {
                final UItem item = UItem.ofFactory(Factory.class);
                item.id = id;
                item.text = title;
                item.subtext = subtitle;
                item.textValue = value;
                return item;
            }
        }
    }
}
