package com.termux.app.activities;

import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Keep;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textview.MaterialTextView;
import com.termux.R;
import com.termux.app.theme.M3ThemeHelper;
import com.termux.shared.activities.ReportActivity;
import com.termux.shared.interact.ShareUtils;
import com.termux.shared.models.ReportInfo;
import com.termux.shared.theme.ThemeUtils;
import com.termux.shared.view.M3DialogUtils;

@Keep
public class M3ReportActivity extends ReportActivity {

    private static final int MENU_MORE = Menu.FIRST;

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(M3ThemeHelper.wrapContext(newBase));
    }

    @Override
    protected android.content.Context wrapM3Context(android.content.Context context) {
        return context;
    }

    @Override
    protected void applyM3Theme() {
        M3ThemeHelper.apply(this);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(Menu.NONE, MENU_MORE, Menu.NONE, "")
            .setIcon(R.drawable.ic_m3_more)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_MORE) {
            showM3ReportMenu();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showM3ReportMenu() {
        if (mReportInfo == null) return;

        View content = getLayoutInflater().inflate(R.layout.m3_context_menu, null, false);
        LinearLayout items = content.findViewById(R.id.m3_context_menu_items);

        MaterialTextView header = new MaterialTextView(this);
        CharSequence title = mReportInfo.reportTitle != null && !mReportInfo.reportTitle.isEmpty()
            ? mReportInfo.reportTitle
            : getString(R.string.about_preference_title);
        header.setText(title);
        header.setTextAppearance(this, com.google.android.material.R.style.TextAppearance_MaterialComponents_Headline6);
        header.setTextColor(ThemeUtils.getSystemAttrColor(this, R.attr.colorOnSurface, 0xFF222222));
        int padding = dp(4);
        header.setPadding(padding, padding, padding, dp(12));
        items.addView(header);

        AlertDialog[] dialog = new AlertDialog[1];
        String markdown = ReportInfo.getReportInfoMarkdownString(mReportInfo);
        addReportAction(items, dialog, R.drawable.ic_m3_share,
            getString(com.termux.shared.R.string.action_share), true,
            () -> ShareUtils.shareText(this, getString(com.termux.shared.R.string.title_report_text), markdown));
        addReportAction(items, dialog, R.drawable.ic_m3_copy,
            getString(com.termux.shared.R.string.action_copy), true,
            () -> ShareUtils.copyTextToClipboard(this, markdown, null));
        addReportAction(items, dialog, R.drawable.ic_m3_save,
            getString(com.termux.shared.R.string.action_save_to_file),
            mReportInfo.reportSaveFilePath != null,
            () -> ShareUtils.saveTextToFile(this, mReportInfo.reportSaveFileLabel,
                mReportInfo.reportSaveFilePath, markdown, true,
                REQUEST_GRANT_STORAGE_PERMISSION_FOR_SAVE_FILE));

        dialog[0] = new MaterialAlertDialogBuilder(this).setView(content).create();
        try { M3DialogUtils.applyM3Window(dialog[0], false); } catch (Throwable ignored) {}
        dialog[0].show();
    }

    private void addReportAction(LinearLayout items, AlertDialog[] dialog, int iconRes,
                                 CharSequence label, boolean enabled, Runnable action) {
        View item = LayoutInflater.from(this).inflate(R.layout.m3_context_menu_item, items, false);
        ((ImageView) item.findViewById(R.id.menu_item_icon)).setImageResource(iconRes);
        ((TextView) item.findViewById(R.id.menu_item_text)).setText(label);
        item.setEnabled(enabled);
        item.setAlpha(enabled ? 1f : 0.5f);
        item.setOnClickListener(v -> {
            if (dialog[0] != null) dialog[0].dismiss();
            if (enabled) action.run();
        });
        items.addView(item);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
