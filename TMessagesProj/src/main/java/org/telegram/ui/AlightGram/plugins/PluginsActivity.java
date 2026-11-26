package org.telegram.ui.AlightGram.plugins;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** "Настройки AlightGram" → "Плагины": enable/disable the plugin system, plugin cards, install button. */
public class PluginsActivity extends UniversalFragment implements NotificationCenter.NotificationCenterDelegate, PluginCell.Delegate {

    private static final int ID_SYSTEM = 1;
    private static final int MENU_MAIN = 9;
    private static final int MENU_INSTALL_FILE = 11;
    private static final int MENU_INFO = 10;
    private static final int REQUEST_PICK_EAF = 7301;

    @Override
    public boolean onFragmentCreate() {
        PluginManager.getInstance().init();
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
        return getString(R.string.AlightGramPlugins);
    }

    @Override
    public View createView(Context context) {
        final View view = super.createView(context);

        final ActionBarMenuItem menu = actionBar.createMenu().addItem(MENU_MAIN, R.drawable.ic_ab_other);
        menu.addSubItem(MENU_INSTALL_FILE, R.drawable.msg_download, getString(R.string.AlightGramInstallFromFile));
        menu.addSubItem(MENU_INFO, R.drawable.msg_info, getString(R.string.AlightGramPluginsInfoTitle));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_INSTALL_FILE) {
                    pickEafFile();
                } else if (id == MENU_INFO) {
                    PluginUi.showInfo(PluginsActivity.this);
                }
            }
        });

        // floating "Библиотека плагинов" button (exteraGram has "Каталог плагинов" in the same place)
        final TextView libraryButton = new TextView(context);
        libraryButton.setTypeface(AndroidUtilities.bold());
        libraryButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        libraryButton.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, getResourceProvider()));
        libraryButton.setText(getString(R.string.AlightGramLibrary));
        libraryButton.setGravity(Gravity.CENTER);
        libraryButton.setPadding(dp(22), 0, dp(22), 0);
        libraryButton.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), Theme.getColor(Theme.key_featuredStickers_addButton, getResourceProvider()), Theme.blendOver(Theme.getColor(Theme.key_featuredStickers_addButton, getResourceProvider()), 0x22FFFFFF)));
        libraryButton.setOnClickListener(v -> presentFragment(new PluginLibraryActivity()));
        ((FrameLayout) view).addView(libraryButton, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 48, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));

        // keep the list clear of the action bar (top) and the floating button (bottom)
        listView.setPadding(listView.getPaddingLeft(), listView.getPaddingTop(), listView.getPaddingRight(), dp(80));
        listView.setClipToPadding(false);
        return view;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final PluginManager manager = PluginManager.getInstance();
        final boolean systemEnabled = manager.isSystemEnabled();

        items.add(UItem.asRippleCheck(ID_SYSTEM, getString(R.string.AlightGramPluginsEnable)).setChecked(systemEnabled));
        items.add(UItem.asShadow(systemEnabled ? null : getString(R.string.AlightGramPluginsDisabledInfo)));

        final ArrayList<EafPlugin> plugins = manager.getPlugins();
        if (plugins.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.AlightGramPluginsEmpty)));
            return;
        }
        for (EafPlugin plugin : plugins) {
            items.add(PluginCell.Factory.of(new PluginCell.Entry(plugin, systemEnabled, this)));
            items.add(UItem.asShadow(null));
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_SYSTEM) {
            final boolean enabled = !PluginManager.getInstance().isSystemEnabled();
            PluginManager.getInstance().setSystemEnabled(enabled);
            if (view instanceof TextCheckCell) {
                final TextCheckCell cell = (TextCheckCell) view;
                cell.setBackgroundColorAnimated(enabled, Theme.getColor(enabled ? Theme.key_windowBackgroundChecked : Theme.key_windowBackgroundUnchecked));
                cell.setChecked(enabled);
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    /* ------------------------------------------------------------- install ------------------------------------------------------------- */

    private void pickEafFile() {
        try {
            final Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(Intent.createChooser(intent, getString(R.string.AlightGramPluginsInstall)), REQUEST_PICK_EAF);
        } catch (Exception e) {
            PluginManager.showError(e.getMessage());
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode != REQUEST_PICK_EAF || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        try {
            PluginUi.showInstallDialog(this, PluginManager.getInstance().preview(data.getData()), null);
        } catch (IllegalArgumentException e) {
            PluginUi.showInvalidDialog(this, e.getMessage());
        }
    }

    /* ------------------------------------------------------------- card actions ------------------------------------------------------------- */

    @Override
    public void onToggle(EafPlugin plugin, boolean enabled) {
        PluginManager.getInstance().setPluginEnabled(plugin, enabled);
        if (enabled && !TextUtils.isEmpty(plugin.error)) {
            PluginManager.showError(formatString(R.string.AlightGramPluginError, plugin.error));
        }
    }

    @Override
    public void onShare(EafPlugin plugin) {
        PluginUi.share(this, plugin);
    }

    @Override
    public void onPin(EafPlugin plugin) {
        PluginManager.getInstance().setPinned(plugin, !plugin.pinned);
    }

    @Override
    public void onSettings(EafPlugin plugin) {
        presentFragment(new PluginSettingsActivity(plugin.id));
    }

    @Override
    public void onLog(EafPlugin plugin) {
        PluginUi.showLog(this, plugin);
    }

    @Override
    public void onDelete(EafPlugin plugin) {
        if (getParentActivity() == null) return;
        final AlertDialog dialog = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
            .setTitle(getString(R.string.AlightGramPluginDeleteTitle))
            .setMessage(formatString(R.string.AlightGramPluginDeleteText, plugin.name))
            .setPositiveButton(getString(R.string.Delete), (d, w) -> PluginManager.getInstance().uninstall(plugin))
            .setNegativeButton(getString(R.string.Cancel), null)
            .create();
        showDialog(dialog);
        final View button = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        if (button instanceof TextView) {
            ((TextView) button).setTextColor(Theme.getColor(Theme.key_text_RedBold, getResourceProvider()));
        }
    }

    @Override
    public void onAuthorClick(EafPlugin plugin) {
        if (plugin.author != null && plugin.author.startsWith("@") && plugin.author.length() > 1) {
            String username = plugin.author.substring(1);
            final int space = username.indexOf(' ');
            if (space > 0) username = username.substring(0, space);
            getMessagesController().openByUserName(username, this, 1);
        }
    }
}
