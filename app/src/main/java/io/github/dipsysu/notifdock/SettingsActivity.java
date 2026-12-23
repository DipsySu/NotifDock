package io.github.dipsysu.notifdock;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** LSPosed settings entry: choose whose ongoing notifications become icons. Changes apply at once. */
public final class SettingsActivity extends Activity {
    private static final class Row {
        final String key, title, detail;
        Row(String key, String title, String detail) { this.key = key; this.title = title; this.detail = detail; }
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Map<String, String> running = new LinkedHashMap<>(), apps = new LinkedHashMap<>();
    private final Map<String, Drawable> icons = new HashMap<>();
    private final Set<String> targets = new HashSet<>();
    private final List<Row> rows = new ArrayList<>();
    private final Rows adapter = new Rows();
    private SharedPreferences prefs;
    private boolean enabled, dark;
    private int ink, muted;
    private String status = "正在连接系统界面…";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (getActionBar() != null) getActionBar().hide();
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        ink = dark ? 0xffeef1f5 : 0xff17202b;
        muted = dark ? 0xff9da8b5 : 0xff5d6977;
        prefs = open();
        enabled = prefs.getBoolean(Contract.KEY_ENABLED, true);
        targets.addAll(prefs.getStringSet(Contract.KEY_TARGETS, Contract.DEFAULT_TARGETS));

        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        ListView list = new ListView(this);
        list.setBackgroundColor(dark ? 0xff101418 : 0xfff5f7fa);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top + dp(12), i.right, i.bottom + dp(12));
            return insets;
        });
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, position, id) -> flip(rows.get(position)));
        setContentView(list);
        int bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        getWindow().getInsetsController().setSystemBarsAppearance(dark ? 0 : bars, bars);
        rebuild();
        worker.execute(this::loadApps);
    }

    @Override protected void onResume() {
        super.onResume();
        sync(false);
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    /** LSPosed permits this mode for enabled modules only. Otherwise Android throws. */
    @SuppressLint("WorldReadableFiles") @SuppressWarnings("deprecation")
    private SharedPreferences open() {
        try { return getSharedPreferences(Contract.PREFS, MODE_WORLD_READABLE); }
        catch (SecurityException e) { return getSharedPreferences(Contract.PREFS, MODE_PRIVATE); }
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Map<String, String> found = new HashMap<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(launcher, 0)) {
            String pkg = r.activityInfo.packageName;
            if (!found.containsKey(pkg)) found.put(pkg, r.activityInfo.applicationInfo.loadLabel(pm).toString());
        }
        List<String> order = new ArrayList<>(found.keySet());
        Collator names = Collator.getInstance(Locale.CHINA);
        order.sort((a, b) -> names.compare(found.get(a), found.get(b)));
        runOnUiThread(() -> {
            for (String pkg : order) apps.put(pkg, found.get(pkg));
            rebuild();
        });
    }

    private void flip(Row row) {
        if (row.key == null) return;
        if (row.key.isEmpty()) enabled = !enabled;
        else if (!targets.remove(row.key)) targets.add(row.key);
        prefs.edit().putBoolean(Contract.KEY_ENABLED, enabled)
                .putStringSet(Contract.KEY_TARGETS, new HashSet<>(targets)).apply();
        adapter.notifyDataSetChanged();
        sync(true);
    }

    /** Hands the settings to SystemUI, when changed, and asks what is ongoing at the moment. */
    private void sync(boolean changed) {
        Intent i = new Intent(Contract.ACTION_SYNC).setPackage(Contract.SYSTEM_UI)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        if (changed) {
            i.putExtra(Contract.KEY_ENABLED, enabled);
            i.putStringArrayListExtra(Contract.KEY_TARGETS, new ArrayList<>(targets));
        }
        sendOrderedBroadcast(i, null, new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent reply) {
                if (!isDestroyed()) received(getResultExtras(true));
            }
        }, null, RESULT_OK, null, null);
    }

    private void received(Bundle reply) {
        String version = reply.getString(Contract.REPLY_VERSION);
        List<String> keys = reply.getStringArrayList(Contract.REPLY_KEYS);
        List<String> labels = reply.getStringArrayList(Contract.REPLY_LABELS);
        running.clear();
        if (version == null || keys == null || labels == null) {
            status = "未生效。请在 LSPosed 中启用并勾选「系统界面」，再重启系统界面";
        } else {
            status = version.equals(Contract.VERSION) ? "已生效" : "已更新，重启系统界面后生效";
            for (int i = 0; i < keys.size(); i++) running.put(keys.get(i), labels.get(i));
        }
        rebuild();
    }

    private void rebuild() {
        rows.clear();
        rows.add(new Row(null, getString(R.string.app_name), "点图标展开通知，再点收起；长按图标打开该应用的通知设置"));
        rows.add(new Row("", "启用收纳", status));
        rows.add(new Row(null, "当前常驻", null));
        for (Map.Entry<String, String> e : running.entrySet()) {
            rows.add(new Row(e.getKey(), e.getValue(), Contract.specialLabel(e.getKey()) == null ? e.getKey() : "系统"));
        }
        for (String t : Contract.DEFAULT_TARGETS) {
            if (!running.containsKey(t)) rows.add(new Row(t, Contract.specialLabel(t), "系统，当前没有通知"));
        }
        rows.add(new Row(null, "其他应用", null));
        List<Row> rest = new ArrayList<>();
        for (Map.Entry<String, String> e : apps.entrySet()) {
            if (running.containsKey(e.getKey())) continue;
            Row row = new Row(e.getKey(), e.getValue(), e.getKey());
            if (targets.contains(e.getKey())) rows.add(row); else rest.add(row);
        }
        rows.addAll(rest);
        adapter.notifyDataSetChanged();
    }

    private Drawable icon(String key) {
        if (!icons.containsKey(key)) {
            Drawable d = null;
            try { d = getPackageManager().getApplicationIcon(key); }
            catch (PackageManager.NameNotFoundException ignored) { }
            icons.put(key, d);
        }
        return icons.get(key);
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private final class Rows extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return rows.get(i).key == null ? 0 : 1; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return rows.get(i).key != null; }

        @Override public View getView(int position, View old, ViewGroup parent) {
            Row row = rows.get(position);
            LinearLayout v = (LinearLayout) (old != null ? old : row.key == null ? heading() : item());
            TextView title = v.findViewById(android.R.id.text1), detail = v.findViewById(android.R.id.text2);
            title.setText(row.title);
            detail.setText(row.detail);
            detail.setVisibility(TextUtils.isEmpty(row.detail) ? View.GONE : View.VISIBLE);
            if (row.key == null) {
                title.setTextSize(position == 0 ? 26 : 14);
                title.setTextColor(position == 0 ? ink : muted);
                return v;
            }
            boolean master = row.key.isEmpty();
            ImageView image = v.findViewById(android.R.id.icon);
            Drawable d = master ? null : icon(row.key);
            image.setImageDrawable(d);
            image.setVisibility(d == null ? View.GONE : View.VISIBLE);
            Switch toggle = v.findViewById(android.R.id.checkbox);
            toggle.setChecked(master ? enabled : targets.contains(row.key));
            v.setAlpha(master || enabled ? 1f : .45f);
            return v;
        }

        private LinearLayout heading() {
            LinearLayout v = new LinearLayout(SettingsActivity.this);
            v.setOrientation(LinearLayout.VERTICAL);
            v.setPadding(dp(22), dp(20), dp(22), dp(6));
            TextView title = text(android.R.id.text1, 14, muted);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            v.addView(title);
            v.addView(text(android.R.id.text2, 13, muted));
            return v;
        }

        private LinearLayout item() {
            LinearLayout v = new LinearLayout(SettingsActivity.this);
            v.setGravity(Gravity.CENTER_VERTICAL);
            v.setMinimumHeight(dp(64));
            v.setPadding(dp(22), dp(9), dp(22), dp(9));
            ImageView image = new ImageView(SettingsActivity.this);
            image.setId(android.R.id.icon);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(38), dp(38));
            size.rightMargin = dp(14);
            v.addView(image, size);
            LinearLayout words = new LinearLayout(SettingsActivity.this);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(text(android.R.id.text1, 16, ink));
            words.addView(text(android.R.id.text2, 12, muted));
            v.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            // The row takes the tap, so the switch only displays the state.
            Switch toggle = new Switch(SettingsActivity.this);
            toggle.setId(android.R.id.checkbox);
            toggle.setClickable(false);
            toggle.setFocusable(false);
            v.addView(toggle);
            return v;
        }

        private TextView text(int id, float size, int color) {
            TextView t = new TextView(SettingsActivity.this);
            t.setId(id);
            t.setTextSize(size);
            t.setTextColor(color);
            return t;
        }
    }
}
