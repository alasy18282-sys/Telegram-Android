package org.telegram.ui.Stars;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.AlightGram.gifts.GiftRentalManager;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.OutlineTextContainerView;
import org.telegram.ui.Components.RadioButton;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

/**
 * AlightGram: "Аренда" for an NFT gift. Looks like the resale sheet (SellGiftEnterPriceSheet):
 *  step 1 — price in Stars (per day);
 *  step 2 — term: 1 day, 7 days, 30 days or a custom number of days.
 */
public class GiftRentSheet extends BottomSheet {

    public interface Callback {
        /** @param done call to close the sheet (after the listing is saved) */
        void onRent(long pricePerDay, int days, Runnable done, Runnable failed);
    }

    private static final int[] PRESET_DAYS = { 1, 7, 30 };
    private static final int CUSTOM = 3;

    private final Theme.ResourcesProvider rp;
    private final long minPrice;
    private final long maxPrice;

    private final AnimatedTextView titleView;
    private final ImageView backButton;
    private final LinearLayout stepPrice;
    private final LinearLayout stepDays;
    private final ButtonWithCounterView buttonView;

    private final OutlineTextContainerView priceOutline;
    private final EditTextBoldCursor priceField;
    private final AnimatedTextView dollarsView;
    private final TextView priceHint;

    private final DayOption[] options = new DayOption[4];
    private final OutlineTextContainerView daysOutline;
    private final EditTextBoldCursor daysField;
    private final TextView totalView;

    private int step;
    private long price;
    private int selectedOption = 1; // 7 days by default
    private int customDays;

    public GiftRentSheet(Context context, Theme.ResourcesProvider resourcesProvider, int currentAccount, Callback callback) {
        super(context, true, resourcesProvider);
        this.rp = resourcesProvider;
        this.currentAccount = currentAccount;
        smoothKeyboardAnimationEnabled = true;
        waitingKeyboard = true;
        minPrice = 1;
        maxPrice = Math.max(1, MessagesController.getInstance(currentAccount).config.starsStarGiftResaleAmountMax.get());
        fixNavigationBar(Theme.getColor(Theme.key_dialogBackground, resourcesProvider));

        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        /* header */
        final FrameLayout header = new FrameLayout(context);
        layout.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56));

        backButton = new ImageView(context);
        backButton.setScaleType(ImageView.ScaleType.CENTER);
        backButton.setImageResource(R.drawable.ic_ab_back);
        backButton.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp), PorterDuff.Mode.SRC_IN));
        backButton.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, rp), Theme.RIPPLE_MASK_CIRCLE_20DP));
        backButton.setOnClickListener(v -> setStep(0, true));
        backButton.setAlpha(0f);
        backButton.setVisibility(View.GONE);
        header.addView(backButton, LayoutHelper.createFrame(44, 44, Gravity.LEFT | Gravity.CENTER_VERTICAL, 10, 0, 0, 0));

        titleView = new AnimatedTextView(context);
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp));
        titleView.setTextSize(dp(20));
        titleView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        titleView.setTypeface(AndroidUtilities.bold());
        header.addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 22, 0, 22, 0));

        final FrameLayout body = new FrameLayout(context);
        layout.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        /* step 1: price */
        stepPrice = new LinearLayout(context);
        stepPrice.setOrientation(LinearLayout.VERTICAL);
        body.addView(stepPrice, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        priceOutline = new OutlineTextContainerView(context);
        priceField = createNumberField(context);
        priceField.setPadding(dp(42), dp(16), dp(16), dp(16));
        priceField.setFilters(new InputFilter[] { new InputFilter.LengthFilter(Long.toString(maxPrice).length()) });
        priceOutline.setLeftPadding(dp(28));
        priceOutline.attachEditText(priceField);
        priceOutline.setForceUseCenter2(true);
        priceOutline.setText(getString(R.string.AlightGramRentPricePerDay));
        priceField.setOnFocusChangeListener((v, f) -> priceOutline.animateSelection(f, !TextUtils.isEmpty(priceField.getText())));
        priceOutline.addView(priceField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        final ImageView star = new ImageView(context);
        star.setImageResource(R.drawable.star_small_inner);
        priceOutline.addView(star, LayoutHelper.createFrame(22, 22, Gravity.LEFT | Gravity.CENTER_VERTICAL, 14, 0, 0, 0));
        dollarsView = new AnimatedTextView(context);
        dollarsView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp));
        dollarsView.setTextSize(dp(13));
        dollarsView.setGravity(Gravity.RIGHT);
        priceOutline.addView(dollarsView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 16, 0));
        stepPrice.addView(priceOutline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 18, 0, 18, 0));

        priceHint = new TextView(context);
        priceHint.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp));
        priceHint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        priceHint.setText(getString(R.string.AlightGramRentPriceHint));
        stepPrice.addView(priceHint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 33, 4, 33, 18));

        priceField.addTextChangedListener(new SimpleWatcher(() -> {
            price = parse(priceField.getText());
            updatePrice(true);
        }));
        /* step 2: days */
        stepDays = new LinearLayout(context);
        stepDays.setOrientation(LinearLayout.VERTICAL);
        stepDays.setVisibility(View.GONE);
        body.addView(stepDays, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        for (int i = 0; i < options.length; i++) {
            final int index = i;
            options[i] = new DayOption(context);
            options[i].setOnClickListener(v -> selectOption(index, true));
            stepDays.addView(options[i], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50));
        }

        daysOutline = new OutlineTextContainerView(context);
        daysField = createNumberField(context);
        daysField.setPadding(dp(16), dp(16), dp(16), dp(16));
        daysField.setFilters(new InputFilter[] { new InputFilter.LengthFilter(3) });
        daysOutline.attachEditText(daysField);
        daysOutline.setForceUseCenter2(true);
        daysOutline.setText(getString(R.string.AlightGramRentDaysInput));
        daysField.setOnFocusChangeListener((v, f) -> daysOutline.animateSelection(f, !TextUtils.isEmpty(daysField.getText())));
        daysOutline.addView(daysField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        daysOutline.setVisibility(View.GONE);
        stepDays.addView(daysOutline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 18, 6, 18, 0));
        daysField.addTextChangedListener(new SimpleWatcher(() -> {
            customDays = (int) Math.min(Integer.MAX_VALUE, parse(daysField.getText()));
            daysOutline.animateError(customDays > GiftRentalManager.MAX_DAYS || (customDays == 0 && daysField.length() > 0) ? 1 : 0);
            updateDays();
        }));

        totalView = new TextView(context);
        totalView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp));
        totalView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        stepDays.addView(totalView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 22, 10, 22, 18));

        /* footer */
        buttonView = new ButtonWithCounterView(context, resourcesProvider).setRound();
        buttonView.setOnClickListener(v -> {
            if (!buttonView.isEnabled() || buttonView.isLoading()) return;
            if (step == 0) {
                setStep(1, true);
            } else {
                AndroidUtilities.hideKeyboard(daysField);
                buttonView.setLoading(true);
                callback.onRent(price, getDays(), this::dismiss, () -> buttonView.setLoading(false));
            }
        });
        layout.addView(buttonView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 18, 0, 18, 8));

        // buttonView — final-поле, присваивается выше, поэтому слушатель, который его
        // читает, регистрируется только здесь: раньше компилятор ругался
        // "variable buttonView might not have been initialized".
        priceField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_NEXT) {
                buttonView.callOnClick();
                return true;
            }
            return false;
        });

        setCustomView(layout);
        selectOption(selectedOption, false);
        setStep(0, false);
        updatePrice(false);
    }

    private EditTextBoldCursor createNumberField(Context context) {
        final EditTextBoldCursor field = new EditTextBoldCursor(context);
        field.setCursorSize(dp(20));
        field.setCursorWidth(1.5f);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        field.setMaxLines(1);
        field.setBackground(null);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp));
        return field;
    }

    private static long parse(CharSequence s) {
        if (TextUtils.isEmpty(s)) return 0;
        try {
            return Long.parseLong(s.toString());
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    private static CharSequence stars(long amount) {
        return StarsIntroActivity.replaceStars("⭐️ " + LocaleController.formatNumber(amount, ' '), 0.9f);
    }

    /* ---------------------------------------------------------------- steps ---------------------------------------------------------------- */

    private void setStep(int newStep, boolean animated) {
        step = newStep;
        final View show = step == 0 ? stepPrice : stepDays;
        final View hide = step == 0 ? stepDays : stepPrice;
        show.setVisibility(View.VISIBLE);
        hide.setVisibility(View.GONE);
        if (animated) {
            show.setAlpha(0f);
            show.setTranslationX(dp(step == 0 ? -24 : 24));
            show.animate().alpha(1f).translationX(0).setDuration(220).start();
        }
        titleView.setText(getString(step == 0 ? R.string.AlightGramRentTitle : R.string.AlightGramRentDaysTitle), animated);
        backButton.setVisibility(step == 1 ? View.VISIBLE : View.GONE);
        backButton.setAlpha(step == 1 ? 1f : 0f);
        ((FrameLayout.LayoutParams) titleView.getLayoutParams()).leftMargin = dp(step == 1 ? 60 : 22);
        titleView.requestLayout();
        buttonView.setText(getString(step == 0 ? R.string.AlightGramRentNext : R.string.AlightGramRentButton), animated);
        if (step == 0) {
            priceField.requestFocus();
            AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(priceField), 50);
            updatePrice(animated);
        } else {
            if (selectedOption == CUSTOM) {
                daysField.requestFocus();
            } else {
                AndroidUtilities.hideKeyboard(priceField);
            }
            updateDays();
        }
    }

    private void updatePrice(boolean animated) {
        final boolean tooBig = price > maxPrice;
        final boolean tooSmall = price > 0 && price < minPrice;
        priceOutline.animateError(tooBig || tooSmall ? 1 : 0);
        if (tooBig) {
            priceOutline.setText(formatString(R.string.AlightGramRentPriceTooMuch, LocaleController.formatNumber(maxPrice, ' ')));
        } else if (tooSmall) {
            priceOutline.setText(formatString(R.string.AlightGramRentPriceTooSmall, LocaleController.formatNumber(minPrice, ' ')));
        } else {
            priceOutline.setText(getString(R.string.AlightGramRentPricePerDay));
        }
        final double rate = MessagesController.getInstance(currentAccount).starsUsdWithdrawRate1000 * 0.00001;
        dollarsView.setText(price > 0 && !tooBig ? "~" + BillingController.getInstance().formatCurrency((long) (price * rate * 100), "USD", 2) : "", animated);
        if (step == 0) {
            setButtonEnabled(price >= minPrice && price <= maxPrice);
        }
        for (int i = 0; i < PRESET_DAYS.length; i++) {
            options[i].set(LocaleController.formatPluralString("Days", PRESET_DAYS[i]), stars(price * PRESET_DAYS[i]));
        }
    }

    private void selectOption(int index, boolean animated) {
        selectedOption = index;
        for (int i = 0; i < options.length; i++) {
            options[i].setChecked(i == index, animated);
        }
        daysOutline.setVisibility(index == CUSTOM ? View.VISIBLE : View.GONE);
        if (index == CUSTOM) {
            daysField.requestFocus();
            AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(daysField), 50);
        } else {
            AndroidUtilities.hideKeyboard(daysField);
        }
        updateDays();
    }

    private int getDays() {
        return selectedOption == CUSTOM ? customDays : PRESET_DAYS[selectedOption];
    }

    private void updateDays() {
        final int days = getDays();
        final boolean valid = days >= 1 && days <= GiftRentalManager.MAX_DAYS;
        options[CUSTOM].set(getString(R.string.AlightGramRentCustomDays), selectedOption == CUSTOM && valid ? stars(price * days) : null);
        if (valid) {
            totalView.setText(LocaleController.formatSpannable(R.string.AlightGramRentTotal, LocaleController.formatPluralString("Days", days), stars(price * days)));
        } else {
            totalView.setText(null);
        }
        if (step == 1) {
            setButtonEnabled(valid);
        }
    }

    private void setButtonEnabled(boolean enabled) {
        buttonView.setEnabled(enabled);
        buttonView.setClickable(enabled);
        buttonView.setAlpha(enabled ? 1f : 0.6f);
    }

    @Override
    public void show() {
        super.show();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(priceField), 50);
    }

    @Override
    public void onBackPressed() {
        if (step == 1) {
            setStep(0, true);
            return;
        }
        super.onBackPressed();
    }

    /* ---------------------------------------------------------------- views ---------------------------------------------------------------- */

    /** Radio row: "7 дней" ............ "⭐ 3 500". */
    private class DayOption extends FrameLayout {
        private final RadioButton radio;
        private final TextView text;
        private final TextView value;

        DayOption(Context context) {
            super(context);
            setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, rp), Theme.RIPPLE_MASK_ALL));
            radio = new RadioButton(context);
            radio.setSize(dp(20));
            radio.setColor(Theme.getColor(Theme.key_radioBackground, rp), Theme.getColor(Theme.key_radioBackgroundChecked, rp));
            addView(radio, LayoutHelper.createFrame(22, 22, Gravity.LEFT | Gravity.CENTER_VERTICAL, 22, 0, 0, 0));
            text = new TextView(context);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            text.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp));
            addView(text, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 64, 0, 0, 0));
            value = new TextView(context);
            value.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            value.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp));
            addView(value, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 22, 0));
        }

        void set(CharSequence title, CharSequence amount) {
            text.setText(title);
            value.setText(amount);
            value.setVisibility(TextUtils.isEmpty(amount) ? GONE : VISIBLE);
        }

        void setChecked(boolean checked, boolean animated) {
            radio.setChecked(checked, animated);
        }
    }

    private static class SimpleWatcher implements TextWatcher {
        private final Runnable onChange;

        SimpleWatcher(Runnable onChange) {
            this.onChange = onChange;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {}

        @Override
        public void afterTextChanged(Editable s) {
            onChange.run();
        }
    }
}
