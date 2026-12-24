package io.github.dipsysu.notifdock;

import android.app.KeyguardManager;
import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XposedHelpers;

/** What is docked. Lives in SystemUI; everything here runs on its main thread. */
final class Dock {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable PUBLISH = Dock::publish;

    private static Context context;
    /** SystemUI's own copy of the settings, so that a restart does not need the module's app. */
    private static SharedPreferences store;
    private static KeyguardManager keyguard;
    /** SystemUI's own filter object: owner of the exclusion, and the way to ask for a new run. */
    private static Object filter;
    /** SystemUI keeps several headers attached and only lays out one. All of them show the same icons. */
    private static final Set<DockBar> bars = new LinkedHashSet<>();
    private static int capacity;

    private static String lastError = "none";
    private static boolean enabled = true;
    private static Set<String> targets = Contract.DEFAULT_TARGETS;

    /** Targets that own a slot, in the order they first showed up, so icons do not jump around. */
    private static final Set<String> slots = new LinkedHashSet<>();
    /** Targets whose notifications the user opened from the icon. */
    private static final Set<String> opened = new HashSet<>();

    // Collected during one run of the pipeline.
    private static boolean active;
    private static final Set<String> groupsWithChildren = new HashSet<>();
    private static final Map<String, StatusBarNotification> present = new LinkedHashMap<>();

    static void beginRun(Collection<?> entries) {
        present.clear();
        groupsWithChildren.clear();
        active = enabled && capacity > 0 && !keyguard.isKeyguardLocked();
        for (Object entry : entries) {
            StatusBarNotification sbn = sbn(entry);
            if (sbn != null && (sbn.getNotification().flags & Rules.GROUP_SUMMARY) == 0) {
                groupsWithChildren.add(sbn.getGroupKey());
            }
        }
        MAIN.removeCallbacks(PUBLISH);
        MAIN.post(PUBLISH);
    }

    /** Whether the entry is shown as an icon instead of a row. */
    static boolean takes(Object owner, Object entry) {
        filter = owner;
        StatusBarNotification sbn = sbn(entry);
        if (sbn == null) return false;
        Notification n = sbn.getNotification();
        String target = Rules.target(sbn.getPackageName(), sbn.getId(), n.getChannelId(), n.flags,
                groupsWithChildren.contains(sbn.getGroupKey()), mustStay(n));
        if (target == null) return false;
        // Of the two ColorOS USB notifications, the connection one carries the USB symbol.
        if (sbn.getId() == Rules.COLOROS_USB_MODE) present.put(target, sbn);
        else present.putIfAbsent(target, sbn);
        if (!active || !targets.contains(target)) return false;
        if (!slots.contains(target)) {
            if (slots.size() >= capacity) return false;
            slots.add(target);
        }
        return !opened.contains(target);
    }

    private static boolean mustStay(Notification n) {
        return n.fullScreenIntent != null || Notification.CATEGORY_CALL.equals(n.category)
                || n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION);
    }

    private static StatusBarNotification sbn(Object entry) {
        return entry == null ? null : (StatusBarNotification) XposedHelpers.callMethod(entry, "getSbn");
    }

    private static void publish() {
        try {
            slots.removeIf(t -> !present.containsKey(t) || !targets.contains(t));
            opened.retainAll(slots);
            List<DockBar.Item> items = new ArrayList<>();
            if (active) for (String t : slots) items.add(new DockBar.Item(t, present.get(t), opened.contains(t)));
            for (DockBar bar : bars) bar.show(items);
        } catch (Throwable e) { fail("publish", e); }
    }

    static void toggle(String target) {
        if (!opened.remove(target)) opened.add(target);
        refresh("toggle");
    }

    static void shadeClosed() {
        if (opened.isEmpty()) return;
        opened.clear();
        refresh("closed");
    }

    /** Runs the pipeline again. Posted, because SystemUI forbids invalidating from inside a run. */
    static void refresh(String reason) {
        MAIN.post(() -> {
            if (filter == null) return;
            try { XposedHelpers.callMethod(filter, "invalidateList", Contract.TAG + " " + reason); }
            catch (Throwable e) { fail("refresh", e); }
        });
    }

    static void add(DockBar bar, Context host) {
        if (!bars.add(bar)) return;
        if (context == null) start(host.getApplicationContext() != null ? host.getApplicationContext() : host);
        refresh("header");
    }

    /** With no room for icons nothing may be hidden, or it would be out of reach. */
    static void measure() {
        int value = 0;
        for (DockBar bar : bars) {
            int c = bar.capacity();
            if (c > 0) value = value == 0 ? c : Math.min(value, c);
        }
        if (capacity == value) return;
        capacity = value;
        // Only the icons that no longer fit give up their slot. Clearing them all would
        // also close what the user opened, when a publish is already waiting.
        int kept = 0;
        for (Iterator<String> i = slots.iterator(); i.hasNext(); ) {
            i.next();
            if (value > 0 && ++kept > value) i.remove();
        }
        refresh("capacity");
    }

    static void remove(DockBar gone) {
        if (bars.remove(gone)) measure();
    }

    private static void start(Context c) {
        keyguard = c.getSystemService(KeyguardManager.class);
        context = c;
        loadPreferences();
        IntentFilter system = new IntentFilter(Intent.ACTION_USER_PRESENT);
        system.addAction(Intent.ACTION_SCREEN_ON);
        system.addAction(Intent.ACTION_SCREEN_OFF);
        c.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) { refresh("keyguard"); }
        }, system, Context.RECEIVER_NOT_EXPORTED);
        c.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) {
                try { sync(this, i); } catch (Throwable e) { fail("sync", e); }
            }
        }, new IntentFilter(Contract.ACTION_SYNC), Contract.PERMISSION, MAIN, Context.RECEIVER_EXPORTED);
    }

    private static void loadPreferences() {
        try {
            // Device protected storage is readable before the first unlock, when SystemUI starts.
            store = context.createDeviceProtectedStorageContext()
                    .getSharedPreferences(Contract.PACKAGE, Context.MODE_PRIVATE);
            enabled = store.getBoolean(Contract.KEY_ENABLED, true);
            targets = new HashSet<>(store.getStringSet(Contract.KEY_TARGETS, Contract.DEFAULT_TARGETS));
        } catch (Throwable e) { fail("preferences", e); }
    }

    private static void sync(BroadcastReceiver receiver, Intent i) {
        if (i.hasExtra(Contract.KEY_ENABLED)) {
            ArrayList<String> list = i.getStringArrayListExtra(Contract.KEY_TARGETS);
            apply(i.getBooleanExtra(Contract.KEY_ENABLED, true),
                    new HashSet<>(list == null ? Collections.<String>emptyList() : list));
        }
        if (!receiver.isOrderedBroadcast()) return;
        ArrayList<String> labels = new ArrayList<>();
        for (String t : present.keySet()) labels.add(label(t));
        Bundle reply = new Bundle();
        reply.putString(Contract.REPLY_VERSION, Contract.VERSION);
        reply.putStringArrayList(Contract.REPLY_KEYS, new ArrayList<>(present.keySet()));
        reply.putStringArrayList(Contract.REPLY_LABELS, labels);
        receiver.setResultExtras(reply);
        receiver.setResultData(state());
    }

    private static void apply(boolean on, Set<String> chosen) {
        if (on == enabled && chosen.equals(targets)) return;
        enabled = on;
        targets = chosen;
        refresh("settings");
        if (store != null) store.edit().putBoolean(Contract.KEY_ENABLED, on)
                .putStringSet(Contract.KEY_TARGETS, new HashSet<>(chosen)).apply();
    }

    /** For troubleshooting over adb: am broadcast prints this. No package names or notification text. */
    private static String state() {
        StringBuilder all = new StringBuilder();
        for (DockBar bar : bars) all.append(bar.state());
        return "enabled=" + enabled + " active=" + active + " locked=" + keyguard.isKeyguardLocked()
                + " capacity=" + capacity + " slots=" + slots.size() + " opened=" + opened.size()
                + " bars=" + all + " error=" + lastError;
    }

    static String label(String target) {
        String special = Contract.specialLabel(target);
        if (special != null) return special;
        try {
            PackageManager pm = context.getPackageManager();
            return pm.getApplicationInfo(target, 0).loadLabel(pm).toString();
        } catch (PackageManager.NameNotFoundException e) { return target; }
    }

    static Drawable appIcon(String target) throws PackageManager.NameNotFoundException {
        return context.getPackageManager().getApplicationIcon(target);
    }

    static void fail(String where, Throwable e) {
        // No package names or notification text in logs.
        lastError = where + ": " + e.getClass().getSimpleName();
        Log.w(Contract.TAG, lastError);
    }

    private Dock() { }
}
