package org.telegram.ui.AlightGram.plugins;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/**
 * Plugin card (like exteraGram): avatar, on/off switch, name, "Версия • @author", description,
 * and a row of actions — share, pin, settings, log, delete.
 */
public class PluginCell extends LinearLayout {

    public interface Delegate {
        void onToggle(EafPlugin plugin, boolean enabled);
        void onShare(EafPlugin plugin);
        void onPin(EafPlugin plugin);
        void onSettings(EafPlugin plugin);
        void onLog(EafPlugin plugin);
        void onDelete(EafPlugin plugin);
        void onAuthorClick(EafPlugin plugin);
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final PluginAvatarView avatarView;
    private final Switch switchView;
    private final TextView nameView;
    private final TextView infoView;
    private final TextView descriptionView;
    private final TextView errorView;
    private final ImageView shareButton, pinButton, settingsButton, logButton, deleteButton;

    private EafPlugin plugin;
    private Delegate delegate;

    public PluginCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setPadding(dp(16), dp(16), dp(16), dp(4));

        final FrameLayout top = new FrameLayout(context);
        avatarView = new PluginAvatarView(context);
        top.addView(avatarView, LayoutHelper.createFrame(56, 56, Gravity.LEFT | Gravity.TOP));

        switchView = new Switch(context, resourcesProvider);
        switchView.setColors(Theme.key_switchTrack, Theme.key_switchTrackChecked, Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhite);
        switchView.setOnClickListener(v -> {
            if (plugin != null && delegate != null) {
                final boolean checked = !switchView.isChecked();
                switchView.setChecked(checked, true);
                delegate.onToggle(plugin, checked);
            }
        });
        top.addView(switchView, LayoutHelper.createFrame(37, 40, Gravity.RIGHT | Gravity.TOP, 0, 0, 2, 0));
        addView(top, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56));

        nameView = new TextView(context);
        nameView.setTypeface(AndroidUtilities.bold());
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        addView(nameView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));

        infoView = new TextView(context);
        infoView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        infoView.setOnClickListener(v -> {
            if (plugin != null && delegate != null) delegate.onAuthorClick(plugin);
        });
        addView(infoView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        descriptionView = new TextView(context);
        descriptionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        descriptionView.setLineSpacing(dp(2), 1f);
        addView(descriptionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));

        errorView = new TextView(context);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        addView(errorView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        final View divider = new View(context) {
            @Override
            protected void onDraw(Canvas canvas) {
                canvas.drawRect(0, 0, getWidth(), getHeight(), Theme.dividerPaint);
            }
        };
        divider.setWillNotDraw(false);
        addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 12, 0, 0));

        final LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        shareButton = addAction(actions, R.drawable.msg_share, v -> delegate.onShare(plugin));
        pinButton = addAction(actions, R.drawable.msg_pin, v -> delegate.onPin(plugin));
        settingsButton = addAction(actions, R.drawable.msg_settings, v -> delegate.onSettings(plugin));
        logButton = addAction(actions, R.drawable.msg_log, v -> delegate.onLog(plugin));
        actions.addView(new View(context), LayoutHelper.createLinear(0, 1, 1f));
        deleteButton = addAction(actions, R.drawable.msg_delete, v -> delegate.onDelete(plugin));
        addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52, -8, 0, -8, 0));
    }

    private ImageView addAction(LinearLayout parent, int icon, OnClickListener listener) {
        final ImageView button = new ImageView(getContext());
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setImageResource(icon);
        button.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), Theme.RIPPLE_MASK_CIRCLE_20DP));
        button.setOnClickListener(v -> {
            if (plugin != null && delegate != null) listener.onClick(v);
        });
        parent.addView(button, LayoutHelper.createLinear(48, 48, 0, 0, 4, 0));
        return button;
    }

    public void set(EafPlugin plugin, boolean systemEnabled, Delegate delegate) {
        this.plugin = plugin;
        this.delegate = delegate;

        final int textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        final int grayColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        final int blueColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, resourcesProvider);
        final int iconColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon, resourcesProvider);
        final int redColor = Theme.getColor(Theme.key_text_RedRegular, resourcesProvider);

        avatarView.set(plugin);
        switchView.setChecked(plugin.enabled, false);

        nameView.setTextColor(textColor);
        nameView.setText(plugin.name);

        final SpannableStringBuilder info = new SpannableStringBuilder(LocaleController.formatString(R.string.AlightGramPluginVersion, plugin.version));
        info.setSpan(new ForegroundColorSpan(grayColor), 0, info.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (!TextUtils.isEmpty(plugin.author)) {
            info.append("  •  ");
            final int start = info.length();
            info.append(plugin.author);
            info.setSpan(new ForegroundColorSpan(plugin.author.startsWith("@") ? blueColor : grayColor), start, info.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        infoView.setText(info);
        infoView.setTextColor(grayColor);

        descriptionView.setTextColor(textColor);
        descriptionView.setText(plugin.description);
        descriptionView.setVisibility(TextUtils.isEmpty(plugin.description) ? GONE : VISIBLE);

        errorView.setTextColor(redColor);
        errorView.setText(plugin.error == null ? null : LocaleController.formatString(R.string.AlightGramPluginError, plugin.error));
        errorView.setVisibility(TextUtils.isEmpty(plugin.error) ? GONE : VISIBLE);

        final PorterDuffColorFilter gray = new PorterDuffColorFilter(iconColor, PorterDuff.Mode.MULTIPLY);
        shareButton.setColorFilter(gray);
        pinButton.setColorFilter(plugin.pinned ? new PorterDuffColorFilter(blueColor, PorterDuff.Mode.MULTIPLY) : gray);
        pinButton.setImageResource(plugin.pinned ? R.drawable.msg_pin_filled : R.drawable.msg_pin);
        settingsButton.setColorFilter(gray);
        settingsButton.setVisibility(plugin.hasSettings() ? VISIBLE : GONE);
        logButton.setColorFilter(gray);
        deleteButton.setColorFilter(new PorterDuffColorFilter(redColor, PorterDuff.Mode.MULTIPLY));

        // the whole system is off → cards are dimmed (state is kept)
        final float alpha = systemEnabled ? 1f : 0.5f;
        avatarView.setAlpha(alpha);
        nameView.setAlpha(alpha);
        infoView.setAlpha(alpha);
        descriptionView.setAlpha(alpha);
        switchView.setAlpha(alpha);
    }

    /** Rounded-square plugin avatar: image from @icon, emoji, or the first letter on a colored background. */
    public static class PluginAvatarView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final android.graphics.Path clip = new android.graphics.Path();
        private EafPlugin plugin;

        private static final int[] COLORS = { 0xFF0186FD, 0xFF7B61FF, 0xFFEB5545, 0xFF3CC48D, 0xFFF29D38, 0xFF2BB3D9, 0xFFD85BC6 };

        public PluginAvatarView(Context context) {
            super(context);
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        public void set(EafPlugin plugin) {
            this.plugin = plugin;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (plugin == null) return;
            rect.set(0, 0, getWidth(), getHeight());
            final float r = dp(14);
            if (plugin.iconBitmap != null && !plugin.iconBitmap.isRecycled()) {
                clip.rewind();
                clip.addRoundRect(rect, r, r, android.graphics.Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clip);
                canvas.drawBitmap(plugin.iconBitmap, null, rect, bitmapPaint);
                canvas.restore();
                return;
            }
            final int color = COLORS[Math.abs(plugin.id.hashCode()) % COLORS.length];
            if (plugin.iconText != null) {
                bgPaint.setColor(ColorUtils.setAlphaComponent(color, 0x33));
                canvas.drawRoundRect(rect, r, r, bgPaint);
                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(getHeight() * 0.5f);
                textPaint.setColor(0xFFFFFFFF);
                drawCentered(canvas, plugin.iconText);
            } else {
                bgPaint.setColor(color);
                canvas.drawRoundRect(rect, r, r, bgPaint);
                textPaint.setTypeface(AndroidUtilities.bold());
                textPaint.setTextSize(getHeight() * 0.42f);
                textPaint.setColor(0xFFFFFFFF);
                drawCentered(canvas, plugin.getLetter());
            }
        }

        private void drawCentered(Canvas canvas, String text) {
            final Paint.FontMetrics fm = textPaint.getFontMetrics();
            canvas.drawText(text, getWidth() / 2f, getHeight() / 2f - (fm.ascent + fm.descent) / 2f, textPaint);
        }
    }

    /* ---------------------------------------------------------------- list item ---------------------------------------------------------------- */

    /** Holder passed through UItem.object. */
    public static class Entry {
        public final EafPlugin plugin;
        public final boolean systemEnabled;
        public final Delegate delegate;

        public Entry(EafPlugin plugin, boolean systemEnabled, Delegate delegate) {
            this.plugin = plugin;
            this.systemEnabled = systemEnabled;
            this.delegate = delegate;
        }
    }

    public static class Factory extends UItem.UItemFactory<PluginCell> {
        static { setup(new Factory()); }

        @Override
        public PluginCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new PluginCell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final Entry entry = (Entry) item.object;
            ((PluginCell) view).set(entry.plugin, entry.systemEnabled, entry.delegate);
        }

        @Override
        public boolean isClickable() {
            return false;
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return false; // plugin state changes in place — always rebind
        }

        public static UItem of(Entry entry) {
            final UItem item = UItem.ofFactory(Factory.class);
            item.id = entry.plugin.id.hashCode();
            item.object = entry;
            return item;
        }
    }
}
