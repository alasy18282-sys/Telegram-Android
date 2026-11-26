package org.telegram.ui.AlightGram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Dialog;
import android.view.View;
import android.widget.LinearLayout;

import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.RadioColorCell;
import org.telegram.ui.Cells.SlideIntChooseView;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;

/** "Настройки AlightGram" → "Внешний вид". */
public class AlightGramAppearanceActivity extends UniversalFragment implements NotificationCenter.NotificationCenterDelegate {

    private static final int ID_SNOW = 1;
    private static final int ID_HIDE_STATUS = 2;
    private static final int ID_CENTER_TITLE = 3;
    private static final int ID_HIDE_STORIES = 4;
    private static final int ID_HIDE_SEARCH = 5;
    private static final int ID_TITLE_TEXT = 6;

    private AlightGramPreviewViews.AvatarPreview avatarPreview;
    private AlightGramPreviewViews.TitlePreview titlePreview;

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.alightGramSettingsChanged);
        getNotificationCenter().addObserver(this, NotificationCenter.updateInterfaces);
        getNotificationCenter().addObserver(this, NotificationCenter.userEmojiStatusUpdated);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.alightGramSettingsChanged);
        getNotificationCenter().removeObserver(this, NotificationCenter.updateInterfaces);
        getNotificationCenter().removeObserver(this, NotificationCenter.userEmojiStatusUpdated);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.alightGramSettingsChanged) {
            // only redraw previews here: rebuilding the list would interrupt slider dragging
            if (titlePreview != null) titlePreview.invalidate();
            if (avatarPreview != null) avatarPreview.invalidate();
        } else if (id == NotificationCenter.updateInterfaces || id == NotificationCenter.userEmojiStatusUpdated) {
            if (titlePreview != null) titlePreview.updateStatus();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView != null) {
            listView.adapter.update(false); // e.g. snow "Вкл./Выкл." after returning from the snow screen
        }
        if (titlePreview != null) {
            titlePreview.updateStatus();
        }
    }

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.AlightGramAppearance);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (avatarPreview == null) {
            avatarPreview = new AlightGramPreviewViews.AvatarPreview(getContext(), getResourceProvider());
        }
        if (titlePreview == null) {
            titlePreview = new AlightGramPreviewViews.TitlePreview(getContext(), currentAccount, getResourceProvider());
        }

        // Закругление аватарок
        items.add(UItem.asHeader(getString(R.string.AlightGramAvatarCorners)));
        items.add(slider(0, AlightGramConfig.avatarCorners, AlightGramConfig.AVATAR_CORNERS_MAX,
            getString(R.string.AlightGramSquare), getString(R.string.AlightGramCircle), true,
            value -> {
                AlightGramConfig.setAvatarCorners(value);
                avatarPreview.invalidate();
            }));
        items.add(UItem.asCustom(avatarPreview));
        items.add(UItem.asShadow(getString(R.string.AlightGramAvatarCornersInfo)));

        // Список чатов
        items.add(UItem.asHeader(getString(R.string.AlightGramChatList)));
        items.add(UItem.asCustom(titlePreview));
        items.add(AlightGramPreviewViews.ArrowCell.Factory.of(ID_SNOW,
            getString(R.string.AlightGramForceSnow),
            getString(R.string.AlightGramForceSnowInfo),
            getString(AlightGramConfig.forceSnow ? R.string.AlightGramOn : R.string.AlightGramOff)));
        items.add(UItem.asCheck(ID_HIDE_STATUS, getString(R.string.AlightGramHideStatus)).setChecked(AlightGramConfig.hideStatus));
        items.add(UItem.asCheck(ID_CENTER_TITLE, getString(R.string.AlightGramCenterTitle)).setChecked(AlightGramConfig.centerTitle));
        items.add(UItem.asCheck(ID_HIDE_STORIES, getString(R.string.AlightGramHideStories)).setChecked(AlightGramConfig.hideStories));
        items.add(UItem.asCheck(ID_HIDE_SEARCH, getString(R.string.AlightGramHideSearch)).setChecked(AlightGramConfig.hideSearch));
        items.add(UItem.asButton(ID_TITLE_TEXT, getString(R.string.AlightGramTitleText), getTitleModeName(AlightGramConfig.titleMode)));
        items.add(UItem.asShadow(getString(R.string.AlightGramTitleTextInfo)));
    }

    /**
     * Slider row in the exteraGram style: labels at both ends, current value in the middle.
     * Used here and on the snow screen.
     */
    static UItem slider(int min, int value, int max, CharSequence minLabel, CharSequence maxLabel, boolean showValue, org.telegram.messenger.Utilities.Callback<Integer> onChange) {
        final UItem item = UItem.asIntSlideView(0, min, value, max, v -> "" + v, onChange);
        item.object = SlideIntChooseView.Options.make(0, new int[] { min, max }, max - min, (type, v) -> {
            if (type < 0) return minLabel;
            if (type > 0) return maxLabel;
            return showValue ? String.valueOf(v) : "";
        });
        return item;
    }

    private static CharSequence getTitleModeName(int mode) {
        switch (mode) {
            case AlightGramConfig.TITLE_USERNAME: return getString(R.string.AlightGramTitleUsername);
            case AlightGramConfig.TITLE_NAME: return getString(R.string.AlightGramTitleName);
            default: return AlightGramConfig.APP_NAME;
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_SNOW:
                presentFragment(new AlightGramSnowActivity());
                break;
            case ID_HIDE_STATUS:
                AlightGramConfig.setHideStatus(!AlightGramConfig.hideStatus);
                setChecked(view, AlightGramConfig.hideStatus);
                break;
            case ID_CENTER_TITLE:
                AlightGramConfig.setCenterTitle(!AlightGramConfig.centerTitle);
                setChecked(view, AlightGramConfig.centerTitle);
                break;
            case ID_HIDE_STORIES:
                AlightGramConfig.setHideStories(!AlightGramConfig.hideStories);
                setChecked(view, AlightGramConfig.hideStories);
                break;
            case ID_HIDE_SEARCH:
                AlightGramConfig.setHideSearch(!AlightGramConfig.hideSearch);
                setChecked(view, AlightGramConfig.hideSearch);
                break;
            case ID_TITLE_TEXT:
                showTitleTextDialog();
                break;
        }
    }

    private void setChecked(View view, boolean checked) {
        if (view instanceof TextCheckCell) {
            ((TextCheckCell) view).setChecked(checked);
        }
        if (titlePreview != null) {
            titlePreview.invalidate();
        }
    }

    /** Same dialog as AyuGram's "Текст в заголовке", without "Чаты". */
    private void showTitleTextDialog() {
        if (getParentActivity() == null) {
            return;
        }
        final AtomicReference<Dialog> dialogRef = new AtomicReference<>();
        final LinearLayout linearLayout = new LinearLayout(getParentActivity());
        linearLayout.setOrientation(LinearLayout.VERTICAL);

        final int[] modes = { AlightGramConfig.TITLE_APP_NAME, AlightGramConfig.TITLE_USERNAME, AlightGramConfig.TITLE_NAME };
        for (int i = 0; i < modes.length; i++) {
            final int mode = modes[i];
            final RadioColorCell cell = new RadioColorCell(getParentActivity(), getResourceProvider());
            cell.setPadding(dp(4), 0, dp(4), 0);
            cell.setCheckColor(Theme.getColor(Theme.key_radioBackground, getResourceProvider()), Theme.getColor(Theme.key_dialogRadioBackgroundChecked, getResourceProvider()));
            cell.setTextAndValue(getTitleModeName(mode), AlightGramConfig.titleMode == mode);
            cell.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, getResourceProvider()), Theme.RIPPLE_MASK_ALL));
            cell.setOnClickListener(v -> {
                AlightGramConfig.setTitleMode(mode);
                if (titlePreview != null) {
                    titlePreview.invalidate();
                }
                listView.adapter.update(true);
                final Dialog dialog = dialogRef.get();
                if (dialog != null) {
                    dialog.dismiss();
                }
            });
            linearLayout.addView(cell);
        }

        final Dialog dialog = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
            .setTitle(getString(R.string.AlightGramTitleText))
            .setView(linearLayout)
            .setNegativeButton(getString(R.string.Cancel), null)
            .create();
        dialogRef.set(dialog);
        showDialog(dialog);
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
