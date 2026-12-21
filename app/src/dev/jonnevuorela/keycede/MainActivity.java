package dev.jonnevuorela.keycede;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int COLOR_BG = 0xFF0B0C0E;
    private static final int COLOR_TEXT = 0xFFF2F3F5;
    private static final int COLOR_DIM = 0xFF8E95A3;
    private static final int COLOR_ACCENT = 0xFF7FB2FF;
    private static final int COLOR_FOCUS = 0xFF3568D4;
    private static final int COLOR_FOCUS_PRESSED = 0xFF284E9F;
    private static final int COLOR_ON = 0xFF6FD69A;
    private static final int COLOR_WARN = 0xFFF0A45C;
    private static final int COLOR_OFF = 0xFFF07C6C;

    private static final int SCREEN_MAIN = 0;
    private static final int SCREEN_CAPTURE = 1;
    private static final int SCREEN_PICKER = 2;
    private static final int SCREEN_CONFIRM = 3;

    private FrameLayout mContent;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();
    private int mScreen = SCREEN_MAIN;
    private int mPickerKeyCode;
    private String mPickerExistingPackage;
    private List<AppCatalog.AppEntry> mCachedApps;
    private boolean mAppsLoading;
    private Runnable mLateRefresh;
    private int mLateRefreshAttempts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setBackgroundColor(COLOR_BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BG);
        root.setPadding(dp(48), dp(34), dp(48), dp(24));

        TextView title = new TextView(this);
        title.setText("Keycede");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(30f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, 0, 0, dp(14));
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mContent = new FrameLayout(this);
        root.addView(mContent, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        showMain();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mScreen == SCREEN_MAIN) {
            showMain();
            scheduleLateRefresh();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mLateRefresh != null) {
            mHandler.removeCallbacks(mLateRefresh);
            mLateRefresh = null;
        }
        if (mScreen == SCREEN_CAPTURE) {
            KeycedeService.stopCapture();
            showMain();
        }
    }

    @Override
    protected void onDestroy() {
        KeycedeService.stopCapture();
        mHandler.removeCallbacksAndMessages(null);
        mExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (mScreen == SCREEN_MAIN) {
            super.onBackPressed();
        } else {
            KeycedeService.stopCapture();
            showMain();
        }
    }

    // ------------------------------------------------------------- styling

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private ColorDrawable solid(int color) {
        return new ColorDrawable(color);
    }

    /** Unfocused rows are plain text; focus is a flat full-width bar. */
    private StateListDrawable rowBackground() {
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused, android.R.attr.state_pressed},
                solid(COLOR_FOCUS_PRESSED));
        background.addState(new int[]{android.R.attr.state_focused}, solid(COLOR_FOCUS));
        background.addState(new int[]{android.R.attr.state_pressed}, solid(COLOR_FOCUS_PRESSED));
        background.addState(new int[]{}, solid(Color.TRANSPARENT));
        return background;
    }

    private StateListDrawable selectorBackground() {
        StateListDrawable selector = new StateListDrawable();
        selector.addState(new int[]{android.R.attr.state_pressed}, solid(COLOR_FOCUS_PRESSED));
        selector.addState(new int[]{}, solid(COLOR_FOCUS));
        return selector;
    }

    private ColorStateList textColor(int normal) {
        return new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_focused}, new int[]{}},
                new int[]{Color.WHITE, normal});
    }

    private TextView makeRow(String text, int normalColor, boolean bold) {
        TextView row = new TextView(this);
        row.setText(text);
        row.setTextSize(18f);
        row.setTextColor(textColor(normalColor));
        if (bold) {
            row.setTypeface(Typeface.DEFAULT_BOLD);
        }
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(15), dp(16), dp(15));
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(rowBackground());
        row.setMinHeight(dp(54));
        return row;
    }

    private TextView makeHeading(String text) {
        TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextColor(COLOR_TEXT);
        heading.setTextSize(24f);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        return heading;
    }

    private TextView makeBody(String text, float sizeSp, int color) {
        TextView body = new TextView(this);
        body.setText(text);
        body.setTextColor(color);
        body.setTextSize(sizeSp);
        body.setLineSpacing(dp(3), 1f);
        return body;
    }

    private LinearLayout.LayoutParams matchWrap(int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMarginDp);
        return lp;
    }

    private void requestFocusLater(final View view) {
        view.post(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing() && !isDestroyed() && view.isAttachedToWindow()) {
                    view.requestFocus();
                }
            }
        });
    }

    // ---------------------------------------------------------------- main

    private void showMain() {
        mScreen = SCREEN_MAIN;
        KeycedeService.stopCapture();
        mContent.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, 0, dp(16));
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean enabledInSettings = isServiceEnabledInSettings();
        boolean connected = KeycedeService.isConnected();
        boolean active = enabledInSettings && connected;

        LinearLayout statusLine = new LinearLayout(this);
        statusLine.setOrientation(LinearLayout.HORIZONTAL);
        statusLine.setGravity(Gravity.CENTER_VERTICAL);

        TextView statusLabel = new TextView(this);
        statusLabel.setText("Accessibility service");
        statusLabel.setTextColor(COLOR_DIM);
        statusLabel.setTextSize(15f);
        statusLine.addView(statusLabel);

        TextView statusValue = new TextView(this);
        String statusText;
        int statusColor;
        if (active) {
            statusText = "On";
            statusColor = COLOR_ON;
        } else if (enabledInSettings) {
            statusText = "Starting…";
            statusColor = COLOR_WARN;
        } else {
            statusText = "Off";
            statusColor = COLOR_OFF;
        }
        statusValue.setText(statusText);
        statusValue.setTextColor(statusColor);
        statusValue.setTextSize(15f);
        statusValue.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams statusValueLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusValueLp.leftMargin = dp(10);
        statusLine.addView(statusValue, statusValueLp);
        col.addView(statusLine, matchWrap(0));

        TextView enableRow = null;
        if (!active) {
            String desc = enabledInSettings
                    ? "Keycede is enabled and waiting for Android to start the service. "
                      + "If this stays here, switch Keycede off and on in Accessibility settings."
                    : "Keycede uses the accessibility service to catch a remote button before the TV "
                      + "acts on it. Turn Keycede on in Accessibility settings.";
            col.addView(makeBody(desc, 15f, COLOR_DIM), matchWrap(6));
            if (!enabledInSettings) {
                col.addView(makeBody(
                        "If the Keycede switch is greyed out in Accessibility, open App info → ⋮ → "
                        + "Allow restricted settings first.",
                        13f, COLOR_DIM), matchWrap(6));
            }
            enableRow = makeRow(enabledInSettings
                    ? "Accessibility settings" : "Turn on accessibility service", COLOR_ACCENT, true);
            enableRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openAccessibilitySettings();
                }
            });
            col.addView(enableRow, matchWrap(14));

            if (!enabledInSettings) {
                TextView appInfo = makeRow("App info", COLOR_TEXT, false);
                appInfo.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openAppInfo();
                    }
                });
                col.addView(appInfo, matchWrap(6));
            }
        }

        TextView remap = makeRow("Remap a remote button", COLOR_ACCENT, true);
        remap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                beginCapture();
            }
        });
        col.addView(remap, matchWrap(20));

        TextView section = new TextView(this);
        section.setText("MAPPINGS");
        section.setTextColor(COLOR_DIM);
        section.setTextSize(12f);
        section.setLetterSpacing(0.08f);
        section.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(section, matchWrap(28));

        List<Mapping> mappings = MappingStore.loadAll(this);
        if (mappings.isEmpty()) {
            TextView empty = makeBody("Nothing remapped yet. Every button does what it normally does.",
                    15f, COLOR_DIM);
            empty.setPadding(0, dp(8), 0, 0);
            col.addView(empty, matchWrap(0));
        } else {
            for (Mapping mapping : mappings) {
                col.addView(buildMappingRow(mapping), matchWrap(6));
            }
            TextView reset = makeRow("Reset all to default", COLOR_DIM, false);
            reset.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmResetAll();
                }
            });
            col.addView(reset, matchWrap(14));
        }

        TextView hint = makeBody("Back, Home, D-pad, OK, volume and power are never captured.",
                13f, COLOR_DIM);
        col.addView(hint, matchWrap(28));

        mContent.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (active) {
            requestFocusLater(remap);
        } else if (enableRow != null) {
            requestFocusLater(enableRow);
        } else {
            requestFocusLater(remap);
        }
        scheduleLateRefresh();
    }

    private View buildMappingRow(final Mapping mapping) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(rowBackground());
        row.setMinimumHeight(dp(56));

        TextView app = new TextView(this);
        app.setText(mapping.appLabel);
        app.setTextSize(18f);
        app.setTypeface(Typeface.DEFAULT_BOLD);
        app.setTextColor(textColor(COLOR_TEXT));
        app.setDuplicateParentStateEnabled(true);
        app.setSingleLine(true);
        app.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(app, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView key = new TextView(this);
        key.setText(KeyLabels.labelFor(mapping.keyCode));
        key.setTextSize(14f);
        key.setTextColor(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_focused}, new int[]{}},
                new int[]{0xFFDCE8FF, COLOR_DIM}));
        key.setDuplicateParentStateEnabled(true);
        key.setSingleLine(true);
        LinearLayout.LayoutParams keyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        keyLp.leftMargin = dp(16);
        row.addView(key, keyLp);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAppPicker(mapping.keyCode);
            }
        });
        return row;
    }

    private void scheduleLateRefresh() {
        if (mLateRefresh != null) {
            mHandler.removeCallbacks(mLateRefresh);
            mLateRefresh = null;
        }
        if (isServiceEnabledInSettings() && !KeycedeService.isConnected()) {
            mLateRefreshAttempts = 0;
            postLateRefresh();
        }
    }

    private void postLateRefresh() {
        mLateRefresh = new Runnable() {
            @Override
            public void run() {
                mLateRefresh = null;
                if (isFinishing() || isDestroyed() || mScreen != SCREEN_MAIN) {
                    return;
                }
                if (KeycedeService.isConnected()) {
                    showMain();
                } else if (mLateRefreshAttempts < 6 && isServiceEnabledInSettings()) {
                    mLateRefreshAttempts++;
                    postLateRefresh();
                }
            }
        };
        mHandler.postDelayed(mLateRefresh, 500);
    }

    private boolean isServiceEnabledInSettings() {
        try {
            int enabled = Settings.Secure.getInt(getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED, 0);
            if (enabled != 1) {
                return false;
            }
            String flat = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (flat == null) {
                return false;
            }
            ComponentName mine = new ComponentName(this, KeycedeService.class);
            for (String part : flat.split(":")) {
                ComponentName found = ComponentName.unflattenFromString(part);
                if (found != null && found.equals(mine)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    private void openAppInfo() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------- capture

    private void beginCapture() {
        if (!KeycedeService.isConnected()) {
            showCaptureUnavailable();
            return;
        }
        KeycedeService.stopCapture();
        mScreen = SCREEN_CAPTURE;
        boolean started = KeycedeService.startCapture(new KeycedeService.CaptureListener() {
            @Override
            public void onKeyCaptured(final int keyCode) {
                mHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed() || mScreen != SCREEN_CAPTURE) {
                            return;
                        }
                        showAppPicker(keyCode);
                    }
                });
            }
        });
        if (!started) {
            showCaptureUnavailable();
            return;
        }
        showCaptureScreen();
    }

    private void showCaptureScreen() {
        mScreen = SCREEN_CAPTURE;
        mContent.removeAllViews();

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        col.addView(makeHeading("Remap a button"), matchWrap(6));
        col.addView(makeBody("Press the remote button you want to change.", 17f, COLOR_TEXT), matchWrap(10));

        TextView listening = new TextView(this);
        listening.setText("Listening for a button press…");
        listening.setTextColor(COLOR_ACCENT);
        listening.setTextSize(20f);
        listening.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(listening, matchWrap(52));

        TextView note = makeBody("The button won't open its normal app while it's being captured. "
                + "If nothing happens, that button isn't sent as a key event on this remote "
                + "and can't be remapped here. Press Back or Cancel to stop.", 14f, COLOR_DIM);
        col.addView(note, matchWrap(12));

        TextView cancel = makeRow("Cancel", COLOR_TEXT, false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                KeycedeService.stopCapture();
                showMain();
            }
        });
        col.addView(cancel, matchWrap(32));

        mContent.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        requestFocusLater(cancel);
    }

    private void showCaptureUnavailable() {
        mScreen = SCREEN_CONFIRM;
        mContent.removeAllViews();

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(makeHeading("Accessibility service is off"), matchWrap(6));
        col.addView(makeBody("Enable Keycede in Accessibility settings first, "
                + "then come back and remap a button.", 17f, COLOR_TEXT), matchWrap(12));

        TextView open = makeRow("Turn on accessibility service", COLOR_ACCENT, true);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAccessibilitySettings();
            }
        });
        col.addView(open, matchWrap(24));

        TextView back = makeRow("Back", COLOR_TEXT, false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMain();
            }
        });
        col.addView(back, matchWrap(6));

        mContent.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        requestFocusLater(open);
    }

    // -------------------------------------------------------------- picker

    private void showAppPicker(final int keyCode) {
        mScreen = SCREEN_PICKER;
        mPickerKeyCode = keyCode;
        KeycedeService.stopCapture();
        mContent.removeAllViews();

        Mapping existing = null;
        for (Mapping mapping : MappingStore.loadAll(this)) {
            if (mapping.keyCode == keyCode) {
                existing = mapping;
                break;
            }
        }
        mPickerExistingPackage = existing != null ? existing.packageName : null;

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(makeHeading("Choose an app"), matchWrap(6));

        TextView subtitle = makeBody(KeyLabels.labelFor(keyCode) + " will open", 15f, COLOR_DIM);
        col.addView(subtitle, matchWrap(4));

        final FrameLayout listBox = new FrameLayout(this);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        listLp.topMargin = dp(14);
        col.addView(listBox, listLp);

        mContent.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (mCachedApps != null) {
            populateAppList(listBox, mCachedApps);
            return;
        }
        if (mAppsLoading) {
            return;
        }

        TextView loading = makeBody("Loading apps…", 16f, COLOR_DIM);
        loading.setPadding(dp(16), dp(16), dp(16), 0);
        listBox.addView(loading);

        mAppsLoading = true;
        final Context appContext = getApplicationContext();
        mExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final List<AppCatalog.AppEntry> apps = AppCatalog.load(appContext);
                mHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        mAppsLoading = false;
                        mCachedApps = apps;
                        if (!isFinishing() && !isDestroyed() && mScreen == SCREEN_PICKER
                                && mPickerKeyCode == keyCode) {
                            showAppPicker(keyCode);
                        }
                    }
                });
            }
        });
    }

    private void populateAppList(FrameLayout container, final List<AppCatalog.AppEntry> apps) {
        container.removeAllViews();
        if (apps.isEmpty()) {
            TextView none = makeBody("No launchable apps found.", 16f, COLOR_DIM);
            none.setPadding(dp(16), dp(16), dp(16), 0);
            container.addView(none);
            return;
        }

        final boolean hasRestore = mPickerExistingPackage != null;
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setBackgroundColor(Color.TRANSPARENT);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, dp(8));
        list.setSelector(selectorBackground());
        list.setVerticalScrollBarEnabled(false);
        list.setAdapter(new AppAdapter(apps, hasRestore));
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (hasRestore && position == 0) {
                    MappingStore.remove(MainActivity.this, mPickerKeyCode);
                    Toast.makeText(MainActivity.this,
                            KeyLabels.labelFor(mPickerKeyCode) + " is back to default.",
                            Toast.LENGTH_SHORT).show();
                    showMain();
                    return;
                }
                int index = position - (hasRestore ? 1 : 0);
                if (index < 0 || index >= apps.size()) {
                    return;
                }
                AppCatalog.AppEntry app = apps.get(index);
                MappingStore.save(MainActivity.this, mPickerKeyCode,
                        app.component, app.packageName, app.label);
                Toast.makeText(MainActivity.this,
                        KeyLabels.labelFor(mPickerKeyCode) + " → " + app.label,
                        Toast.LENGTH_SHORT).show();
                showMain();
            }
        });
        container.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int startPos = 0;
        if (hasRestore) {
            startPos = 1;
            for (int i = 0; i < apps.size(); i++) {
                if (apps.get(i).packageName.equals(mPickerExistingPackage)) {
                    startPos = i + 1;
                    break;
                }
            }
        }
        if (startPos >= list.getAdapter().getCount()) {
            startPos = 0;
        }
        list.setSelection(startPos);
        requestFocusLater(list);
    }

    private final class AppAdapter extends BaseAdapter {
        private final List<AppCatalog.AppEntry> mApps;
        private final boolean mHasRestore;

        AppAdapter(List<AppCatalog.AppEntry> apps, boolean hasRestore) {
            mApps = apps;
            mHasRestore = hasRestore;
        }

        @Override
        public int getCount() {
            return mApps.size() + (mHasRestore ? 1 : 0);
        }

        @Override
        public AppCatalog.AppEntry getItem(int position) {
            if (mHasRestore) {
                if (position == 0) {
                    return null;
                }
                position--;
            }
            return mApps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (mHasRestore && position == 0) {
                TextView restore = new TextView(MainActivity.this);
                restore.setText("Restore default action");
                restore.setTextColor(COLOR_TEXT);
                restore.setTextSize(18f);
                restore.setGravity(Gravity.CENTER_VERTICAL);
                restore.setPadding(dp(16), dp(10), dp(16), dp(10));
                restore.setMinimumHeight(dp(64));
                return restore;
            }
            int index = position - (mHasRestore ? 1 : 0);
            AppCatalog.AppEntry app = mApps.get(index);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(10), dp(16), dp(10));
            row.setMinimumHeight(dp(64));

            ImageView icon = new ImageView(MainActivity.this);
            icon.setImageDrawable(app.icon);
            row.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

            TextView label = new TextView(MainActivity.this);
            label.setText(app.label);
            label.setTextColor(COLOR_TEXT);
            label.setTextSize(18f);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelLp.leftMargin = dp(16);
            row.addView(label, labelLp);
            return row;
        }
    }

    // -------------------------------------------------------------- confirm

    private void confirmResetAll() {
        showConfirm("Reset all mappings?",
                "Every remapped button goes back to its original action. Your apps are not touched.",
                "Reset all",
                new Runnable() {
                    @Override
                    public void run() {
                        MappingStore.clear(MainActivity.this);
                        Toast.makeText(MainActivity.this,
                                "All buttons are back to default.", Toast.LENGTH_SHORT).show();
                        showMain();
                    }
                });
    }

    private void showConfirm(String title, String message, String confirmLabel,
                             final Runnable onConfirm) {
        mScreen = SCREEN_CONFIRM;
        KeycedeService.stopCapture();
        mContent.removeAllViews();

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(makeHeading(title), matchWrap(6));
        col.addView(makeBody(message, 17f, COLOR_TEXT), matchWrap(12));

        TextView confirm = makeRow(confirmLabel, COLOR_ACCENT, true);
        confirm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onConfirm.run();
            }
        });
        col.addView(confirm, matchWrap(26));

        TextView cancel = makeRow("Cancel", COLOR_TEXT, false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMain();
            }
        });
        col.addView(cancel, matchWrap(6));

        mContent.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        requestFocusLater(cancel);
    }
}
