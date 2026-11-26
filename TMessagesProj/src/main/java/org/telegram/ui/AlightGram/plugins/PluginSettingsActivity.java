package org.telegram.ui.AlightGram.plugins;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.NotificationsCheckCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/**
 * Settings of one plugin, built from its getSettings():
 * header, switch, input, button, text.
 */
public class PluginSettingsActivity extends UniversalFragment {

    private final String pluginId;
    private final ArrayList<PluginRuntime.SettingItem> settingItems = new ArrayList<>();

    public PluginSettingsActivity(String pluginId) {
        this.pluginId = pluginId;
    }

    private EafPlugin plugin() {
        return PluginManager.getInstance().getPlugin(pluginId);
    }

    @Override
    protected CharSequence getTitle() {
        final EafPlugin plugin = plugin();
        return plugin != null ? plugin.name : "";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        final EafPlugin plugin = plugin();
        settingItems.clear();
        if (plugin != null) {
            settingItems.addAll(PluginManager.getInstance().getSettingItems(plugin));
        }
        if (settingItems.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.AlightGramPluginNoSettings)));
            return;
        }
        boolean needShadow = false;
        for (int i = 0; i < settingItems.size(); i++) {
            final PluginRuntime.SettingItem s = settingItems.get(i);
            final int id = i + 1;
            final String title = s.title == null ? "" : s.title;
            switch (s.type) {
                case "header":
                    if (needShadow) items.add(UItem.asShadow(null));
                    items.add(UItem.asHeader(title));
                    needShadow = true;
                    break;
                case "switch": {
                    final boolean checked = getBoolean(plugin, s);
                    if (TextUtils.isEmpty(s.subtitle)) {
                        items.add(UItem.asCheck(id, title).setChecked(checked));
                    } else {
                        items.add(UItem.asButtonCheck(id, title, s.subtitle).setChecked(checked));
                    }
                    needShadow = true;
                    break;
                }
                case "input":
                    items.add(UItem.asButton(id, title, getStringValue(plugin, s)));
                    needShadow = true;
                    break;
                case "button":
                    items.add(UItem.asButton(id, title));
                    needShadow = true;
                    break;
                case "text":
                case "info":
                    items.add(UItem.asShadow(title));
                    needShadow = false;
                    break;
            }
        }
        if (needShadow) {
            items.add(UItem.asShadow(null));
        }
    }

    private static boolean getBoolean(EafPlugin plugin, PluginRuntime.SettingItem s) {
        final Object v = s.key == null ? null : PluginManager.getInstance().getSetting(plugin, s.key);
        if (v instanceof Boolean) return (Boolean) v;
        return Boolean.TRUE.equals(s.defaultValue);
    }

    private static String getStringValue(EafPlugin plugin, PluginRuntime.SettingItem s) {
        final Object v = s.key == null ? null : PluginManager.getInstance().getSetting(plugin, s.key);
        if (v != null) return v instanceof Double && ((Double) v) % 1 == 0 ? String.valueOf(((Double) v).longValue()) : String.valueOf(v);
        return s.defaultValue == null ? "" : String.valueOf(s.defaultValue);
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        final EafPlugin plugin = plugin();
        final int index = item.id - 1;
        if (plugin == null || index < 0 || index >= settingItems.size()) return;
        final PluginRuntime.SettingItem s = settingItems.get(index);
        switch (s.type) {
            case "switch": {
                if (s.key == null) return;
                final boolean checked = !getBoolean(plugin, s);
                PluginManager.getInstance().putSetting(plugin, s.key, checked);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(checked);
                } else if (view instanceof NotificationsCheckCell) {
                    ((NotificationsCheckCell) view).setChecked(checked);
                }
                break;
            }
            case "input":
                showInputDialog(plugin, s);
                break;
            case "button":
                PluginManager.getInstance().onSettingButton(plugin, s);
                break;
        }
    }

    private void showInputDialog(EafPlugin plugin, PluginRuntime.SettingItem s) {
        if (getParentActivity() == null || s.key == null) return;
        final EditText editText = new EditText(getParentActivity());
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3, getResourceProvider()));
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        editText.setText(getStringValue(plugin, s));
        editText.setSelection(editText.length());
        if (!TextUtils.isEmpty(s.subtitle)) editText.setHint(s.subtitle);
        final FrameLayout container = new FrameLayout(getParentActivity());
        container.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 20, 4, 20, 0));

        final AlertDialog dialog = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
            .setTitle(s.title)
            .setView(container)
            .setPositiveButton(getString(R.string.Save), (d, w) -> {
                PluginManager.getInstance().putSetting(plugin, s.key, editText.getText().toString());
                listView.adapter.update(true);
            })
            .setNegativeButton(getString(R.string.Cancel), null)
            .create();
        showDialog(dialog);
        editText.requestFocus();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(editText), 200);
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
