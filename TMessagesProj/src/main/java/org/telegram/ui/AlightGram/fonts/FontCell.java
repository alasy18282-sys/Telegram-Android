package org.telegram.ui.AlightGram.fonts;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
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
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.Switch;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/** Compact font card: "Аа" sample in the font, name, description, (delete for user fonts) and the on/off switch. */
public class FontCell extends FrameLayout {

    public interface Delegate {
        void onToggle(FontManager.FontEntry font, boolean enabled);
        void onDelete(FontManager.FontEntry font);
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final SampleView sampleView;
    private final TextView nameView;
    private final TextView descriptionView;
    private final ImageView deleteButton;
    private final Switch switchView;

    private FontManager.FontEntry font;
    private Delegate delegate;

    public FontCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setBackground(Theme.getSelectorDrawable(false));
        setMinimumHeight(dp(72));

        sampleView = new SampleView(context);
        addView(sampleView, LayoutHelper.createFrame(46, 46, Gravity.LEFT | Gravity.CENTER_VERTICAL, 16, 0, 0, 0));

        final LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        nameView = new TextView(context);
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        nameView.setTypeface(AndroidUtilities.bold());
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(nameView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        descriptionView = new TextView(context);
        descriptionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        descriptionView.setMaxLines(2);
        descriptionView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(descriptionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 76, 12, 70, 12));

        switchView = new Switch(context, resourcesProvider);
        switchView.setColors(Theme.key_switchTrack, Theme.key_switchTrackChecked, Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhite);
        addView(switchView, LayoutHelper.createFrame(37, 40, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 18, 0));

        deleteButton = new ImageView(context);
        deleteButton.setScaleType(ImageView.ScaleType.CENTER);
        deleteButton.setImageResource(R.drawable.msg_delete);
        deleteButton.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), Theme.RIPPLE_MASK_CIRCLE_20DP));
        deleteButton.setOnClickListener(v -> {
            if (font != null && delegate != null) delegate.onDelete(font);
        });
        addView(deleteButton, LayoutHelper.createFrame(40, 40, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 62, 0));
    }

    /** Toggles the switch; the whole card is clickable. */
    public void toggle() {
        if (font == null || delegate == null) return;
        final boolean checked = !switchView.isChecked();
        switchView.setChecked(checked, true);
        delegate.onToggle(font, checked);
    }

    public void set(FontManager.FontEntry font, boolean checked, Typeface typeface, CharSequence description, Delegate delegate) {
        this.font = font;
        this.delegate = delegate;
        sampleView.set(typeface);
        nameView.setText(font.name);
        nameView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        descriptionView.setText(description);
        descriptionView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
        descriptionView.setVisibility(TextUtils.isEmpty(description) ? GONE : VISIBLE);
        switchView.setChecked(checked, false);
        deleteButton.setVisibility(font.isUser() ? VISIBLE : GONE);
        deleteButton.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_text_RedRegular, resourcesProvider), PorterDuff.Mode.MULTIPLY));
        final LayoutParams lp = (LayoutParams) ((View) nameView.getParent()).getLayoutParams();
        lp.rightMargin = dp(font.isUser() ? 108 : 70);
    }

    /** Rounded square with "Аа" drawn in the font. */
    private class SampleView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        SampleView(Context context) {
            super(context);
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        void set(Typeface typeface) {
            textPaint.setTypeface(typeface);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, resourcesProvider);
            bgPaint.setColor(ColorUtils.setAlphaComponent(accent, 0x2A));
            rect.set(0, 0, getWidth(), getHeight());
            canvas.drawRoundRect(rect, dp(12), dp(12), bgPaint);
            textPaint.setColor(accent);
            textPaint.setTextSize(dp(20));
            final Paint.FontMetrics fm = textPaint.getFontMetrics();
            canvas.drawText("Аа", getWidth() / 2f, getHeight() / 2f - (fm.ascent + fm.descent) / 2f, textPaint);
        }
    }

    /* ---------------------------------------------------------------- list item ---------------------------------------------------------------- */

    public static class Entry {
        public final FontManager.FontEntry font;
        public final boolean checked;
        public final Typeface typeface;
        public final CharSequence description;
        public final Delegate delegate;

        public Entry(FontManager.FontEntry font, boolean checked, Typeface typeface, CharSequence description, Delegate delegate) {
            this.font = font;
            this.checked = checked;
            this.typeface = typeface;
            this.description = description;
            this.delegate = delegate;
        }
    }

    public static class Factory extends UItem.UItemFactory<FontCell> {
        static { setup(new Factory()); }

        @Override
        public FontCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new FontCell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            final Entry e = (Entry) item.object;
            ((FontCell) view).set(e.font, e.checked, e.typeface, e.description, e.delegate);
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return false;
        }

        public static UItem of(Entry entry) {
            final UItem item = UItem.ofFactory(Factory.class);
            item.id = entry.font.id.hashCode();
            item.object = entry;
            return item;
        }
    }
}
