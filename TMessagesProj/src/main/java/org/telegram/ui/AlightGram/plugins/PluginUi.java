package org.telegram.ui.AlightGram.plugins;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Locale;

/** Dialogs and helpers of the plugin system: install preview, share, log, info. */
public class PluginUi {

    public static boolean isEafName(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(EafPlugin.EXTENSION);
    }

    /** Hook from AndroidUtilities.openForView: tapping an .eaf document in a chat opens the install dialog. */
    public static boolean openEafFile(File file, String fileName) {
        if (!isEafName(fileName) && !isEafName(file.getName())) {
            return false;
        }
        final BaseFragment fragment = LaunchActivity.getLastFragment();
        if (fragment == null || fragment.getParentActivity() == null) {
            return false;
        }
        try {
            showInstallDialog(fragment, PluginManager.getInstance().preview(file), null);
        } catch (IllegalArgumentException e) {
            showInvalidDialog(fragment, e.getMessage());
        }
        return true;
    }

    public static void showInvalidDialog(BaseFragment fragment, String reason) {
        if (fragment.getParentActivity() == null) return;
        new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
            .setTitle(getString(R.string.AlightGramPluginInstallTitle))
            .setMessage(formatString(R.string.AlightGramPluginInvalid, reason))
            .setPositiveButton(getString(R.string.OK), null)
            .show();
    }

    /** Preview of the plugin (avatar, name, version, author, description) + a warning, with "Установить"/"Обновить". */
    public static void showInstallDialog(BaseFragment fragment, EafPlugin parsed, Runnable onInstalled) {
        final Context context = fragment.getParentActivity();
        if (context == null) return;
        final Theme.ResourcesProvider rp = fragment.getResourceProvider();
        final boolean update = PluginManager.getInstance().isInstalled(parsed.id);

        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(24), dp(4), dp(24), dp(4));

        final PluginCell.PluginAvatarView avatar = new PluginCell.PluginAvatarView(context);
        avatar.set(parsed);
        layout.addView(avatar, LayoutHelper.createLinear(72, 72, Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));

        final TextView name = new TextView(context);
        name.setTypeface(AndroidUtilities.bold());
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        name.setGravity(Gravity.CENTER);
        name.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        name.setText(parsed.name);
        layout.addView(name, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));

        final TextView info = new TextView(context);
        info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        info.setGravity(Gravity.CENTER);
        info.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, rp));
        info.setText(formatString(R.string.AlightGramPluginVersion, parsed.version) + (TextUtils.isEmpty(parsed.author) ? "" : "  •  " + parsed.author));
        layout.addView(info, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        if (!TextUtils.isEmpty(parsed.description)) {
            final TextView description = new TextView(context);
            description.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            description.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
            description.setText(parsed.description);
            layout.addView(description, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 14, 0, 0));
        }

        // AlightGram: safety scan of the plugin's code, shown before install
        final PluginScanner.Report report = PluginScanner.scan(parsed.source);
        layout.addView(buildScanView(context, rp, report), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));

        final TextView warning = new TextView(context);
        warning.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        warning.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, rp));
        warning.setText(getString(report.isSafe() ? R.string.AlightGramPluginInstallWarning : R.string.AlightGramScanTrust));
        layout.addView(warning, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 14, 0, 0));

        final ScrollView scrollView = new ScrollView(context);
        scrollView.addView(layout);

        final boolean danger = report.overall == PluginScanner.Risk.DANGER;
        final String installText = getString(danger ? R.string.AlightGramScanInstallAnyway
            : update ? R.string.AlightGramPluginUpdateButton : R.string.AlightGramPluginInstallButton);
        final AlertDialog dialog = new AlertDialog.Builder(context, rp)
            .setTitle(getString(update ? R.string.AlightGramPluginUpdateTitle : R.string.AlightGramPluginInstallTitle))
            .setView(scrollView)
            .setPositiveButton(installText, (d, which) -> {
                try {
                    final EafPlugin installed = PluginManager.getInstance().install(parsed);
                    BulletinFactory.global().createSimpleBulletin(R.raw.contact_check, formatString(R.string.AlightGramPluginInstalled, installed.name)).show();
                    if (!TextUtils.isEmpty(installed.error)) {
                        PluginManager.showError(formatString(R.string.AlightGramPluginError, installed.error));
                    }
                    if (onInstalled != null) {
                        onInstalled.run();
                    }
                } catch (IllegalArgumentException e) {
                    showInvalidDialog(fragment, e.getMessage());
                }
            })
            .setNegativeButton(getString(R.string.Cancel), null)
            .create();
        dialog.show();
        if (danger) {
            final android.view.View button = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
            if (button instanceof TextView) {
                ((TextView) button).setTextColor(Theme.getColor(Theme.key_text_RedBold, rp));
            }
        }
    }

    private static final int COLOR_SAFE = 0xFF4CB04E;
    private static final int COLOR_WARNING = 0xFFE8A33D;
    private static final int COLOR_DANGER = 0xFFE8544B;

    private static int riskColor(PluginScanner.Risk risk) {
        switch (risk) {
            case DANGER: return COLOR_DANGER;
            case WARNING: return COLOR_WARNING;
            default: return COLOR_SAFE;
        }
    }

    /** Verdict line + one row per finding (coloured dot, title, detail). */
    private static LinearLayout buildScanView(Context context, Theme.ResourcesProvider rp, PluginScanner.Report report) {
        final LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.setBackground(Theme.createRoundRectDrawable(dp(12), Theme.multAlpha(riskColor(report.overall), 0.12f)));

        final int verdictRes = report.overall == PluginScanner.Risk.DANGER ? R.string.AlightGramScanDanger
            : report.overall == PluginScanner.Risk.WARNING ? R.string.AlightGramScanWarning : R.string.AlightGramScanSafe;
        final TextView verdict = new TextView(context);
        verdict.setTypeface(AndroidUtilities.bold());
        verdict.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        verdict.setTextColor(riskColor(report.overall));
        verdict.setText(verdictText(context, report.overall) + getString(verdictRes));
        box.addView(verdict, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        if (report.isSafe()) {
            final TextView ok = new TextView(context);
            ok.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            ok.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, rp));
            ok.setText(getString(R.string.AlightGramScanSafeInfo));
            box.addView(ok, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
            return box;
        }
        for (PluginScanner.Kind kind : report.findings) {
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);

            final TextView dot = new TextView(context);
            dot.setBackground(Theme.createCircleDrawable(dp(8), riskColor(kind.level)));
            row.addView(dot, LayoutHelper.createLinear(8, 8, 0, 7, 10, 0));

            final LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            final TextView title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
            title.setText(getString(kindTitle(kind)));
            texts.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            final TextView detail = new TextView(context);
            detail.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            detail.setTextColor(Theme.getColor(Theme.key_dialogTextGray3, rp));
            detail.setText(getString(kindDetail(kind)));
            texts.addView(detail, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
            row.addView(texts, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            box.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));
        }
        return box;
    }

    private static String verdictText(Context context, PluginScanner.Risk risk) {
        return (risk == PluginScanner.Risk.DANGER ? "⛔  " : risk == PluginScanner.Risk.WARNING ? "⚠️  " : "✓  ");
    }

    private static int kindTitle(PluginScanner.Kind kind) {
        switch (kind) {
            case SANDBOX_ESCAPE: return R.string.AlightGramScanEscape;
            case DYNAMIC_CODE: return R.string.AlightGramScanDynamic;
            case OBFUSCATION: return R.string.AlightGramScanObfuscation;
            case READS_MESSAGES: return R.string.AlightGramScanReadsMessages;
            case SENDS_MESSAGES: return R.string.AlightGramScanSends;
            case READS_PROFILE: return R.string.AlightGramScanProfile;
            case OPENS_LINKS: return R.string.AlightGramScanLinks;
            default: return R.string.AlightGramScanInsecure;
        }
    }

    private static int kindDetail(PluginScanner.Kind kind) {
        switch (kind) {
            case SANDBOX_ESCAPE: return R.string.AlightGramScanEscapeInfo;
            case DYNAMIC_CODE: return R.string.AlightGramScanDynamicInfo;
            case OBFUSCATION: return R.string.AlightGramScanObfuscationInfo;
            case READS_MESSAGES: return R.string.AlightGramScanReadsMessagesInfo;
            case SENDS_MESSAGES: return R.string.AlightGramScanSendsInfo;
            case READS_PROFILE: return R.string.AlightGramScanProfileInfo;
            case OPENS_LINKS: return R.string.AlightGramScanLinksInfo;
            default: return R.string.AlightGramScanInsecureInfo;
        }
    }

    /** Shares the .eaf file through the system share sheet (Telegram chats included). */
    public static void share(BaseFragment fragment, EafPlugin plugin) {
        if (plugin.file == null || fragment.getParentActivity() == null) return;
        try {
            final File dir = new File(ApplicationLoader.getFilesDirFixed(), "cache");
            dir.mkdirs();
            final File copy = new File(dir, plugin.id + EafPlugin.EXTENSION);
            try (FileInputStream in = new FileInputStream(plugin.file); FileOutputStream out = new FileOutputStream(copy)) {
                final byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
            final Uri uri = FileProvider.getUriForFile(fragment.getParentActivity(), ApplicationLoader.getApplicationId() + ".provider", copy);
            final Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/octet-stream");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            fragment.getParentActivity().startActivity(Intent.createChooser(intent, plugin.name));
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static void showLog(BaseFragment fragment, EafPlugin plugin) {
        if (fragment.getParentActivity() == null) return;
        final ArrayList<String> lines = PluginManager.getInstance().getLogs(plugin);
        final String text = lines.isEmpty() ? getString(R.string.AlightGramPluginLogEmpty) : TextUtils.join("\n", lines);
        new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
            .setTitle(plugin.name + " — " + getString(R.string.AlightGramPluginLog))
            .setMessage(text)
            .setPositiveButton(getString(R.string.OK), null)
            .setNeutralButton(getString(R.string.Copy), (d, w) -> AndroidUtilities.addToClipboard(text))
            .show();
    }

    public static void showInfo(BaseFragment fragment) {
        if (fragment.getParentActivity() == null) return;
        new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
            .setTitle(getString(R.string.AlightGramPluginsInfoTitle))
            .setMessage(getString(R.string.AlightGramPluginsInfoText))
            .setPositiveButton(getString(R.string.OK), null)
            .show();
    }
}
