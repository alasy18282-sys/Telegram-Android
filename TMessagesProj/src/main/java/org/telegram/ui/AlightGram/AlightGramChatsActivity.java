package org.telegram.ui.AlightGram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.AlightGram.deleted.DeletedMessages;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** "Настройки AlightGram" → "Чаты": deleted messages (keep, preview, trash colour presets). */
public class AlightGramChatsActivity extends UniversalFragment {

    private static final int ID_SAVE_DELETED = 1;

    private PreviewView previewView;
    private ColorPresetsView presetsView;

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.AlightGramChats);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (previewView == null) previewView = new PreviewView(getContext());
        if (presetsView == null) presetsView = new ColorPresetsView(getContext());

        items.add(UItem.asHeader(getString(R.string.AlightGramDeletedMessages)));
        items.add(UItem.asCheck(ID_SAVE_DELETED, getString(R.string.AlightGramSaveDeleted)).setChecked(DeletedMessages.isEnabled()));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.AlightGramDeletedPreview)));
        items.add(UItem.asCustom(previewView));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.AlightGramTrashColor)));
        items.add(UItem.asCustom(presetsView));
        items.add(UItem.asShadow(getString(R.string.AlightGramDeletedInfo)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_SAVE_DELETED) {
            DeletedMessages.setEnabled(!DeletedMessages.isEnabled());
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(DeletedMessages.isEnabled());
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private Drawable trashDrawable(int timeColor) {
        final Drawable d = getContext().getResources().getDrawable(R.drawable.msg_delete).mutate();
        final int c = DeletedMessages.COLORS[DeletedMessages.getColorIndex()];
        d.setColorFilter(new PorterDuffColorFilter(c != 0 ? c : timeColor, PorterDuff.Mode.SRC_IN));
        return d;
    }

    /* ---------------------------------------------------------------- preview ---------------------------------------------------------------- */

    /** Three bubbles on the chat wallpaper; the middle one is a deleted message. */
    private class PreviewView extends View {
        private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint timePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Rect bounds = new Rect();
        private StaticLayout[] layouts;
        private int layoutsWidth;

        PreviewView(Context context) {
            super(context);
            textPaint.setTextSize(dp(15));
            timePaint.setTextSize(dp(12));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(196), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final Theme.ResourcesProvider rp = getResourceProvider();
            // wallpaper
            final Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
            canvas.save();
            rect.set(dp(12), 0, getWidth() - dp(12), getHeight());
            final android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(rect, dp(14), dp(14), android.graphics.Path.Direction.CW);
            canvas.clipPath(clip);
            if (wallpaper != null) {
                final float scale = Math.max(rect.width() / Math.max(1, wallpaper.getIntrinsicWidth()), rect.height() / Math.max(1, wallpaper.getIntrinsicHeight()));
                final int w = wallpaper.getIntrinsicWidth() > 0 ? (int) (wallpaper.getIntrinsicWidth() * scale) : (int) rect.width();
                final int h = wallpaper.getIntrinsicHeight() > 0 ? (int) (wallpaper.getIntrinsicHeight() * scale) : (int) rect.height();
                final int l = (int) (rect.centerX() - w / 2f), t = (int) (rect.centerY() - h / 2f);
                wallpaper.setBounds(l, t, l + w, t + h);
                wallpaper.draw(canvas);
            } else {
                bubblePaint.setColor(Theme.getColor(Theme.key_chat_wallpaper, rp));
                canvas.drawRect(rect, bubblePaint);
            }

            final int maxWidth = (int) (rect.width() * 0.68f);
            if (layouts == null || layoutsWidth != maxWidth) {
                layoutsWidth = maxWidth;
                final String[] texts = { getString(R.string.AlightGramPreviewMsg1), getString(R.string.AlightGramPreviewMsg2), getString(R.string.AlightGramPreviewMsg3) };
                layouts = new StaticLayout[3];
                for (int i = 0; i < 3; i++) {
                    layouts[i] = StaticLayout.Builder.obtain(texts[i], 0, texts[i].length(), textPaint, maxWidth - dp(80)).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
                }
            }
            float y = dp(14);
            y = drawBubble(canvas, 0, false, false, "18:41", y);
            y = drawBubble(canvas, 1, false, true, "18:42", y + dp(6));
            drawBubble(canvas, 2, true, false, "18:43", y + dp(6));
            canvas.restore();
        }

        private float drawBubble(Canvas canvas, int index, boolean out, boolean deleted, String time, float top) {
            final Theme.ResourcesProvider rp = getResourceProvider();
            final StaticLayout layout = layouts[index];
            float textWidth = 0;
            for (int i = 0; i < layout.getLineCount(); i++) textWidth = Math.max(textWidth, layout.getLineWidth(i));
            final int timeColor = Theme.getColor(out ? Theme.key_chat_outTimeText : Theme.key_chat_inTimeText, rp);
            timePaint.setColor(timeColor);
            final float timeWidth = timePaint.measureText(time) + (deleted ? dp(14 + 4) : 0);
            final float lastLine = layout.getLineWidth(layout.getLineCount() - 1);
            final boolean timeOnNewLine = lastLine + dp(10) + timeWidth > layout.getWidth();
            final float contentWidth = timeOnNewLine ? Math.max(textWidth, timeWidth) : Math.max(textWidth, lastLine + dp(10) + timeWidth);
            final float bubbleW = contentWidth + dp(24);
            final float bubbleH = layout.getHeight() + dp(16) + (timeOnNewLine ? dp(16) : 0);
            final float left = out ? getWidth() - dp(24) - bubbleW : dp(24);

            final int alpha = deleted ? (int) (255 * DeletedMessages.ALPHA) : 255;
            if (alpha != 255) {
                canvas.saveLayerAlpha(left - dp(2), top - dp(2), left + bubbleW + dp(2), top + bubbleH + dp(2), alpha);
            }
            bubblePaint.setColor(Theme.getColor(out ? Theme.key_chat_outBubble : Theme.key_chat_inBubble, rp));
            rect.set(left, top, left + bubbleW, top + bubbleH);
            canvas.drawRoundRect(rect, dp(16), dp(16), bubblePaint);

            textPaint.setColor(Theme.getColor(out ? Theme.key_chat_messageTextOut : Theme.key_chat_messageTextIn, rp));
            canvas.save();
            canvas.translate(left + dp(12), top + dp(8));
            layout.draw(canvas);
            canvas.restore();

            final float timeY = top + bubbleH - dp(8);
            float tx = left + bubbleW - dp(12) - timeWidth;
            if (deleted) {
                final Drawable trash = trashDrawable(timeColor);
                final int size = dp(14);
                trash.setBounds((int) tx, (int) (timeY - size + dp(1)), (int) tx + size, (int) (timeY + dp(1)));
                trash.draw(canvas);
                tx += size + dp(4);
            }
            canvas.drawText(time, tx, timeY, timePaint);
            if (alpha != 255) {
                canvas.restore();
            }
            return top + bubbleH;
        }
    }

    /* ---------------------------------------------------------------- colour presets ---------------------------------------------------------------- */

    /** Row of colour circles with a trash icon; the selected one has a ring. */
    private class ColorPresetsView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);

        ColorPresetsView(Context context) {
            super(context);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(dp(2));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(64), MeasureSpec.EXACTLY));
        }

        private float cellWidth() {
            return (getWidth() - dp(32)) / (float) DeletedMessages.COLORS.length;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final Theme.ResourcesProvider rp = getResourceProvider();
            final float cell = cellWidth();
            final float radius = Math.min(cell / 2f - dp(4), dp(16));
            final int selected = DeletedMessages.getColorIndex();
            final Drawable icon = getContext().getResources().getDrawable(R.drawable.msg_delete).mutate();
            for (int i = 0; i < DeletedMessages.COLORS.length; i++) {
                final float cx = dp(16) + cell * (i + 0.5f);
                final float cy = getHeight() / 2f;
                int color = DeletedMessages.COLORS[i];
                if (color == 0) color = Theme.getColor(Theme.key_chat_inTimeText, rp);
                fill.setColor(color);
                canvas.drawCircle(cx, cy, i == selected ? radius - dp(4) : radius, fill);
                if (i == selected) {
                    ring.setColor(color);
                    canvas.drawCircle(cx, cy, radius, ring);
                }
                final int s = (int) (radius * (i == selected ? 0.95f : 1.1f));
                icon.setColorFilter(new PorterDuffColorFilter(ColorUtils.calculateLuminance(color) > 0.6 ? 0xFF000000 : 0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
                icon.setBounds((int) (cx - s / 2f), (int) (cy - s / 2f), (int) (cx + s / 2f), (int) (cy + s / 2f));
                icon.draw(canvas);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                final int index = (int) ((event.getX() - dp(16)) / cellWidth());
                if (index >= 0 && index < DeletedMessages.COLORS.length && index != DeletedMessages.getColorIndex()) {
                    DeletedMessages.setColorIndex(index);
                    invalidate();
                    if (previewView != null) previewView.invalidate();
                    performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                }
                return true;
            }
            return super.onTouchEvent(event);
        }
    }
}
