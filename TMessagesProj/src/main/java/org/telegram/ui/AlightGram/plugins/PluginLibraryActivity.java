package org.telegram.ui.AlightGram.plugins;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.List;

/** "Плагины" → "Библиотека плагинов": published plugins, each checked before install. */
public class PluginLibraryActivity extends UniversalFragment implements NotificationCenter.NotificationCenterDelegate {

    private final List<PluginLibrary.Entry> entries = new ArrayList<>();
    private boolean loaded;

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.alightGramPluginsChanged);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.alightGramPluginsChanged);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.alightGramPluginsChanged && listView != null) {
            listView.adapter.update(true);
        }
    }

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.AlightGramLibraryTitle);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (!loaded) {
            loaded = true;
            entries.addAll(PluginLibrary.loadBundled());
        }
        if (entries.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.AlightGramLibraryEmpty)));
            return;
        }
        items.add(UItem.asShadow(getString(R.string.AlightGramLibraryInfo)));
        for (PluginLibrary.Entry entry : entries) {
            items.add(UItem.asCustom(getCell(entry)));
            items.add(UItem.asShadow(null));
        }
    }

    private final java.util.HashMap<String, LibraryCell> cells = new java.util.HashMap<>();

    private LibraryCell getCell(PluginLibrary.Entry entry) {
        LibraryCell cell = cells.get(entry.id);
        if (cell == null) {
            cell = new LibraryCell(getContext(), getResourceProvider());
            cell.set(entry);
            cells.put(entry.id, cell);
        } else {
            cell.refresh();
        }
        return cell;
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void install(PluginLibrary.Entry entry) {
        final String source = PluginLibrary.readBundledSource(entry);
        if (source == null) {
            PluginManager.showError(getString(R.string.AlightGramPluginInvalid));
            return;
        }
        try {
            PluginUi.showInstallDialog(this, EafPlugin.parse(source), () -> {
                if (listView != null) listView.adapter.update(true);
            });
        } catch (IllegalArgumentException e) {
            PluginUi.showInvalidDialog(this, e.getMessage());
        }
    }

    /** Avatar, name, author, description and an Install / Installed button. */
    private class LibraryCell extends FrameLayout {
        private final PluginCell.PluginAvatarView avatar;
        private final TextView nameView;
        private final TextView descriptionView;
        private final TextView button;
        private PluginLibrary.Entry entry;
        private EafPlugin display;

        LibraryCell(Context context, Theme.ResourcesProvider rp) {
            super(context);
            setPadding(dp(16), dp(12), dp(14), dp(14));
            setMinimumHeight(dp(76));

            avatar = new PluginCell.PluginAvatarView(context);
            addView(avatar, LayoutHelper.createFrame(44, 44, Gravity.LEFT | Gravity.TOP, 0, 2, 0, 0));

            nameView = new TextView(context);
            nameView.setTypeface(AndroidUtilities.bold());
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            nameView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp));
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            addView(nameView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 60, 0, 96, 0));

            descriptionView = new TextView(context);
            descriptionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            descriptionView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp));
            addView(descriptionView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 60, 22, 16, 0));

            button = new TextView(context);
            button.setTypeface(AndroidUtilities.bold());
            button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            button.setGravity(Gravity.CENTER);
            button.setPadding(dp(14), 0, dp(14), 0);
            addView(button, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 32, Gravity.RIGHT | Gravity.TOP, 0, 4, 0, 0));
            button.setOnClickListener(v -> {
                if (entry != null && !PluginManager.getInstance().isInstalled(entry.id)) {
                    install(entry);
                }
            });
        }

        void set(PluginLibrary.Entry entry) {
            this.entry = entry;
            display = new EafPlugin();
            display.id = entry.id;
            display.name = entry.name;
            display.iconText = entry.icon;
            avatar.set(display);
            nameView.setText(TextUtils.isEmpty(entry.author) ? entry.name : entry.name + "  ·  " + entry.author);
            descriptionView.setText(entry.description);
            descriptionView.setVisibility(TextUtils.isEmpty(entry.description) ? GONE : VISIBLE);
            refresh();
        }

        void refresh() {
            final boolean installed = entry != null && PluginManager.getInstance().isInstalled(entry.id);
            button.setText(getString(installed ? R.string.AlightGramLibraryInstalled : R.string.AlightGramLibraryInstall));
            final Theme.ResourcesProvider rp = getResourceProvider();
            if (installed) {
                button.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, rp));
                button.setBackground(null);
                button.setClickable(false);
            } else {
                button.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, rp));
                button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(16),
                    Theme.getColor(Theme.key_featuredStickers_addButton, rp),
                    Theme.blendOver(Theme.getColor(Theme.key_featuredStickers_addButton, rp), 0x22FFFFFF)));
                button.setClickable(true);
            }
        }
    }
}
