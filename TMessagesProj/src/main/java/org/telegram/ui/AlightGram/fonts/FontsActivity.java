package org.telegram.ui.AlightGram.fonts;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.HashMap;

/** "Настройки AlightGram" → "Кастомные шрифты". */
public class FontsActivity extends UniversalFragment implements FontCell.Delegate {

    private static final int ID_RESTART = 1;
    private static final int REQUEST_PICK_TTF = 7302;

    private PreviewView previewView;
    private final HashMap<String, Boolean> cyrillicCache = new HashMap<>();

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.AlightGramFonts);
    }

    @Override
    public View createView(Context context) {
        final View view = super.createView(context);

        final TextView addButton = new TextView(context);
        addButton.setTypeface(AndroidUtilities.bold());
        addButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        final int buttonText = Theme.getColor(Theme.key_featuredStickers_buttonText, getResourceProvider());
        final int buttonColor = Theme.getColor(Theme.key_featuredStickers_addButton, getResourceProvider());
        addButton.setTextColor(buttonText);
        addButton.setText(getString(R.string.AlightGramFontsAdd));
        addButton.setGravity(Gravity.CENTER);
        addButton.setPadding(dp(20), 0, dp(22), 0);
        final Drawable plus = context.getResources().getDrawable(R.drawable.msg_add).mutate();
        plus.setColorFilter(new PorterDuffColorFilter(buttonText, PorterDuff.Mode.MULTIPLY));
        addButton.setCompoundDrawablesWithIntrinsicBounds(plus, null, null, null);
        addButton.setCompoundDrawablePadding(dp(8));
        addButton.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), buttonColor, Theme.blendOver(buttonColor, 0x22FFFFFF)));
        addButton.setOnClickListener(v -> pickFont());
        ((FrameLayout) view).addView(addButton, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 48, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        listView.setPadding(listView.getPaddingLeft(), listView.getPaddingTop(), listView.getPaddingRight(), dp(80));
        listView.setClipToPadding(false);
        return view;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final FontManager manager = FontManager.getInstance();
        final String selected = manager.getSelectedId();
        if (previewView == null) {
            previewView = new PreviewView(getContext());
        }
        previewView.setTypeface(manager.getTypeface(manager.findFont(selected)));

        items.add(UItem.asHeader(getString(R.string.AlightGramFontsPreview)));
        items.add(UItem.asCustom(previewView));
        if (manager.needsRestart()) {
            items.add(UItem.asButton(ID_RESTART, R.drawable.msg_retry, getString(R.string.AlightGramFontsRestartNow)).accent());
        }
        items.add(UItem.asShadow(getString(R.string.AlightGramFontsInfo)));

        items.add(UItem.asHeader(getString(R.string.AlightGramFontsBuiltIn)));
        final ArrayList<FontManager.FontEntry> builtIn = manager.getBuiltInFonts();
        for (int i = 0; i < builtIn.size(); i++) {
            final FontManager.FontEntry font = builtIn.get(i);
            items.add(FontCell.Factory.of(new FontCell.Entry(font, font.id.equals(selected), manager.getTypeface(font), describe(font), this)));
            items.add(UItem.asShadow(null));
        }

        items.add(UItem.asHeader(getString(R.string.AlightGramFontsUser)));
        final ArrayList<FontManager.FontEntry> userFonts = manager.getUserFonts();
        if (userFonts.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.AlightGramFontsUserEmpty)));
        }
        for (FontManager.FontEntry font : userFonts) {
            items.add(FontCell.Factory.of(new FontCell.Entry(font, font.id.equals(selected), manager.getTypeface(font), describe(font), this)));
            items.add(UItem.asShadow(null));
        }
    }

    private CharSequence describe(FontManager.FontEntry font) {
        Boolean cyrillic = cyrillicCache.get(font.id);
        if (cyrillic == null) {
            cyrillicCache.put(font.id, cyrillic = FontManager.getInstance().hasCyrillic(font));
        }
        final StringBuilder sb = new StringBuilder();
        if (font.isUser()) {
            sb.append(formatString(R.string.AlightGramFontsUserDescription, AndroidUtilities.formatFileSize(font.optimizedSize)));
            if (font.originalSize > font.optimizedSize) {
                sb.append("\n").append(formatString(R.string.AlightGramFontsOptimized, AndroidUtilities.formatFileSize(font.originalSize), AndroidUtilities.formatFileSize(font.optimizedSize)));
            }
        } else {
            sb.append(font.description);
        }
        if (!cyrillic) {
            sb.append(" • ").append(getString(R.string.AlightGramFontsNoCyrillic));
        }
        return sb;
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_RESTART && item.object == null) {
            if (getParentActivity() != null) {
                FontManager.restartApp(getParentActivity());
            }
        } else if (view instanceof FontCell) {
            ((FontCell) view).toggle();
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    /* ---------------------------------------------------------------- toggle ---------------------------------------------------------------- */

    @Override
    public void onToggle(FontManager.FontEntry font, boolean enabled) {
        // only one font at a time: turning one on turns the others off
        FontManager.getInstance().setSelected(enabled ? font.id : "");
        listView.adapter.update(true);
        showRestartBanner();
    }

    private void showRestartBanner() {
        BulletinFactory.of(this).createSimpleBulletin(
            R.raw.info,
            getString(R.string.AlightGramFontsRestart),
            getString(R.string.AlightGramFontsRestartButton),
            () -> {
                if (getParentActivity() != null) {
                    FontManager.restartApp(getParentActivity());
                }
            }
        ).show(true); // from the top of the screen
    }

    @Override
    public void onDelete(FontManager.FontEntry font) {
        if (getParentActivity() == null) return;
        final boolean wasSelected = font.id.equals(FontManager.getInstance().getSelectedId());
        final AlertDialog dialog = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
            .setTitle(getString(R.string.AlightGramFontsDeleteTitle))
            .setMessage(formatString(R.string.AlightGramFontsDeleteText, font.name))
            .setPositiveButton(getString(R.string.Delete), (d, w) -> {
                FontManager.getInstance().deleteUserFont(font);
                cyrillicCache.remove(font.id);
                listView.adapter.update(true);
                if (wasSelected || FontManager.getInstance().needsRestart()) {
                    showRestartBanner();
                }
            })
            .setNegativeButton(getString(R.string.Cancel), null)
            .create();
        showDialog(dialog);
        final View button = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        if (button instanceof TextView) {
            ((TextView) button).setTextColor(Theme.getColor(Theme.key_text_RedBold, getResourceProvider()));
        }
    }

    /* ---------------------------------------------------------------- import ---------------------------------------------------------------- */

    private void pickFont() {
        try {
            final Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "font/ttf", "font/otf", "application/x-font-ttf", "application/x-font-truetype", "application/font-sfnt", "application/octet-stream" });
            startActivityForResult(Intent.createChooser(intent, getString(R.string.AlightGramFontsAdd)), REQUEST_PICK_TTF);
        } catch (Exception e) {
            showError(e.getMessage());
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != REQUEST_PICK_TTF || resultCode != Activity.RESULT_OK || data == null || data.getData() == null || getParentActivity() == null) {
            return;
        }
        final Uri uri = data.getData();
        final String displayName = queryName(uri);
        final AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCanCancel(false);
        progress.show();
        // reading + optimizing a big font takes a moment: do it off the UI thread
        Utilities.globalQueue.postRunnable(() -> {
            FontManager.FontEntry added = null;
            String error = null;
            try {
                added = FontManager.getInstance().importFont(uri, displayName);
            } catch (IllegalArgumentException e) {
                error = e.getMessage();
            } catch (Throwable e) {
                error = String.valueOf(e.getMessage());
            }
            final FontManager.FontEntry finalAdded = added;
            final String finalError = error;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    progress.dismiss();
                } catch (Exception ignore) {
                }
                if (finalAdded != null) {
                    listView.adapter.update(true);
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, formatString(R.string.AlightGramFontsAdded, finalAdded.name)).show();
                } else {
                    showError(finalError);
                }
            });
        });
    }

    private String queryName(Uri uri) {
        try (Cursor cursor = getParentActivity().getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private void showError(String reason) {
        if (getParentActivity() == null) return;
        new AlertDialog.Builder(getParentActivity(), getResourceProvider())
            .setTitle(getString(R.string.AlightGramFonts))
            .setMessage(formatString(R.string.AlightGramFontsInvalid, reason))
            .setPositiveButton(getString(R.string.OK), null)
            .show();
    }

    /* ---------------------------------------------------------------- preview ---------------------------------------------------------------- */

    /** Card with sample text in the selected font. */
    private class PreviewView extends View {
        private final TextPaint bigPaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        private final TextPaint textPaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint cardPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private StaticLayout layout;
        private int layoutWidth;
        private Typeface typeface;

        PreviewView(Context context) {
            super(context);
            bigPaint.setTextSize(dp(30));
            textPaint.setTextSize(dp(16));
        }

        void setTypeface(Typeface typeface) {
            if (this.typeface != typeface) {
                this.typeface = typeface;
                layout = null;
                invalidate();
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(136), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final int text = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider());
            final int bg = Theme.getColor(Theme.key_windowBackgroundWhite, getResourceProvider());
            cardPaint.setColor(ColorUtils.blendARGB(bg, text, 0.04f));
            rect.set(dp(21), dp(6), getWidth() - dp(21), getHeight() - dp(14));
            canvas.drawRoundRect(rect, dp(14), dp(14), cardPaint);

            final Typeface t = typeface != null ? typeface : Typeface.DEFAULT;
            bigPaint.setTypeface(t);
            textPaint.setTypeface(t);
            bigPaint.setColor(text);
            textPaint.setColor(ColorUtils.setAlphaComponent(text, 0xCC));

            canvas.drawText("Аа Бб Вв 123", rect.left + dp(16), rect.top + dp(42), bigPaint);

            final int width = (int) rect.width() - dp(32);
            if (layout == null || layoutWidth != width) {
                layoutWidth = width;
                final String sample = getString(R.string.AlightGramFontsSample);
                layout = StaticLayout.Builder.obtain(sample, 0, sample.length(), textPaint, Math.max(1, width))
                    .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
            }
            canvas.save();
            canvas.translate(rect.left + dp(16), rect.top + dp(58));
            layout.draw(canvas);
            canvas.restore();
        }
    }
}
