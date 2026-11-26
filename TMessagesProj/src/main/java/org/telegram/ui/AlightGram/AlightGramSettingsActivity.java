package org.telegram.ui.AlightGram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Settings → "Настройки AlightGram".
 * Layout mirrors the exteraGram settings screen: app icon + name + version,
 * a "Categories" section and a "Links" section.
 */
public class AlightGramSettingsActivity extends UniversalFragment {

    public static final int ICON_COLOR = 0xFF0186FD;

    private static final String CHANNEL_USERNAME = "AlightGram";
    private static final String CHAT_USERNAME = "ChatAlightGram";
    private static final String BLOG_USERNAME = "PageDevs";
    private static final String WEBSITE = "alightgram.ru";

    private static final int ID_GENERAL = 1;
    private static final int ID_APPEARANCE = 2;
    private static final int ID_CHATS = 3;
    private static final int ID_PLUGINS = 4;
    private static final int ID_OTHER = 5;
    private static final int ID_FONTS = 6;

    private static final int ID_CHANNEL = 10;
    private static final int ID_CHAT = 11;
    private static final int ID_BLOG = 12;
    private static final int ID_WEBSITE = 13;

    private View headerView;

    @Override
    protected CharSequence getTitle() {
        // Like exteraGram: only the back button in the action bar, the name is in the header.
        return "";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (headerView == null) {
            headerView = createHeader(getContext());
        }
        items.add(UItem.asCustom(headerView));

        items.add(UItem.asHeader(getString(R.string.AlightGramCategories)));
        items.add(UItem.asButton(ID_GENERAL, R.drawable.alightgram_general, getString(R.string.AlightGramGeneral)));
        items.add(UItem.asButton(ID_APPEARANCE, R.drawable.alightgram_appearance, getString(R.string.AlightGramAppearance)));
        items.add(UItem.asButton(ID_CHATS, R.drawable.alightgram_chats, getString(R.string.AlightGramChats)));
        items.add(UItem.asButton(ID_FONTS, R.drawable.alightgram_fonts, getString(R.string.AlightGramFonts)));
        items.add(UItem.asButton(ID_PLUGINS, R.drawable.alightgram_plugins, getString(R.string.AlightGramPlugins)));
        items.add(UItem.asButton(ID_OTHER, R.drawable.alightgram_other, getString(R.string.AlightGramOther)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.AlightGramLinks)));
        items.add(UItem.asButton(ID_CHANNEL, R.drawable.alightgram_channel, getString(R.string.AlightGramChannel), "@" + CHANNEL_USERNAME));
        items.add(UItem.asButton(ID_CHAT, R.drawable.alightgram_chat, getString(R.string.AlightGramChat), "@" + CHAT_USERNAME));
        items.add(UItem.asButton(ID_BLOG, R.drawable.alightgram_blog, getString(R.string.AlightGramBlog), "@" + BLOG_USERNAME));
        items.add(UItem.asButton(ID_WEBSITE, R.drawable.alightgram_website, getString(R.string.AlightGramWebsite), WEBSITE));
        items.add(UItem.asShadow(null));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_GENERAL:
                presentFragment(new AlightGramCategoryActivity(getString(R.string.AlightGramGeneral)));
                break;
            case ID_APPEARANCE:
                presentFragment(new AlightGramAppearanceActivity());
                break;
            case ID_CHATS:
                presentFragment(new AlightGramChatsActivity());
                break;
            case ID_FONTS:
                presentFragment(new org.telegram.ui.AlightGram.fonts.FontsActivity());
                break;
            case ID_PLUGINS:
                presentFragment(new org.telegram.ui.AlightGram.plugins.PluginsActivity());
                break;
            case ID_OTHER:
                presentFragment(new AlightGramCategoryActivity(getString(R.string.AlightGramOther)));
                break;
            case ID_CHANNEL:
                getMessagesController().openByUserName(CHANNEL_USERNAME, this, 1);
                break;
            case ID_CHAT:
                getMessagesController().openByUserName(CHAT_USERNAME, this, 1);
                break;
            case ID_BLOG:
                getMessagesController().openByUserName(BLOG_USERNAME, this, 1);
                break;
            case ID_WEBSITE:
                Browser.openUrl(getParentActivity(), "https://" + WEBSITE);
                break;
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        final String link;
        switch (item.id) {
            case ID_CHANNEL: link = "https://t.me/" + CHANNEL_USERNAME; break;
            case ID_CHAT: link = "https://t.me/" + CHAT_USERNAME; break;
            case ID_BLOG: link = "https://t.me/" + BLOG_USERNAME; break;
            case ID_WEBSITE: link = "https://" + WEBSITE; break;
            default: return false;
        }
        AndroidUtilities.addToClipboard(link);
        return true;
    }

    private View createHeader(Context context) {
        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(0, dp(8), 0, dp(20));

        final FrameLayout iconLayout = new FrameLayout(context);
        final GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setColor(ICON_COLOR);
        iconBackground.setCornerRadius(dp(22));
        iconLayout.setBackground(iconBackground);
        final ImageView iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconView.setImageResource(R.drawable.settings_alightgram);
        iconLayout.addView(iconView, LayoutHelper.createFrame(56, 56, Gravity.CENTER));
        layout.addView(iconLayout, LayoutHelper.createLinear(80, 80, Gravity.CENTER_HORIZONTAL));

        final TextView titleView = new TextView(context);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
        titleView.setGravity(Gravity.CENTER);
        titleView.setText("AlightGram");
        layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 14, 0, 0));

        final TextView versionView = new TextView(context);
        versionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        versionView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, getResourceProvider()));
        versionView.setGravity(Gravity.CENTER);
        versionView.setText(getVersionText());
        layout.addView(versionView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 4, 0, 0));

        return layout;
    }

    /** "13.1.1 (72379)" — version name and full version code, same format as exteraGram. */
    private static String getVersionText() {
        try {
            final Context context = ApplicationLoader.applicationContext;
            final PackageInfo pInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return String.format(Locale.US, "%s (%d)", pInfo.versionName, pInfo.versionCode);
        } catch (Exception e) {
            FileLog.e(e);
            return BuildVars.BUILD_VERSION_STRING;
        }
    }
}
