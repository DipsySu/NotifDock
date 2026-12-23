package io.github.dipsysu.notifdock;

import android.util.Log;
import android.view.ViewGroup;

import java.util.Collection;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Hooks for ColorOS 17 SystemUI (17.99.02, separate notification panel).
 *
 * Notifications are taken out in SystemUI's own list pipeline rather than by hiding row views, so
 * spacing, grouping and the empty state are all computed by the system. If any of these hooks
 * cannot be placed nothing is ever filtered, and the shade behaves as if the module were absent.
 */
public final class DockHook implements IXposedHookLoadPackage {
    private static final String COLLECTION = "com.android.systemui.statusbar.notification.collection.";
    private static final String BUILDER = COLLECTION + "ShadeListBuilder";
    private static final String FILTER = COLLECTION + "coordinator.HideNotifsForOtherUsersCoordinator$1";
    private static final String ENTRY = COLLECTION + "NotificationEntry";
    private static final String HEADER = "com.oplus.systemui.separate.OplusQSSimpleHeader";
    private static final String PANEL = "com.android.systemui.shade.PanelType";
    private static final String EXPANSION = "com.android.systemui.shade.ShadeExpansionStateManager";

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam app) {
        if (!Contract.SYSTEM_UI.equals(app.packageName) || !Contract.SYSTEM_UI.equals(app.processName)) return;
        try {
            ClassLoader loader = app.classLoader;
            Class<?> entry = XposedHelpers.findClass(ENTRY, loader);

            // Every run of the pipeline starts by filtering the complete set of notifications.
            XposedBridge.hookMethod(XposedHelpers.findMethodExact(BUILDER, loader, "filterNotifs",
                    Collection.class, java.util.List.class, java.util.List.class, java.util.List.class),
                    new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    try {
                        if (call.args[3] == XposedHelpers.getObjectField(call.thisObject, "mNotifPreGroupFilters")) {
                            Dock.beginRun((Collection<?>) call.args[0]);
                        }
                    } catch (Throwable e) { Dock.fail("run", e); }
                }
            });

            // The first stock filter. An entry it lets through is filtered out here when it is docked.
            XposedBridge.hookMethod(XposedHelpers.findMethodExact(FILTER, loader, "shouldFilterOut",
                    entry, long.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) {
                    if (call.hasThrowable() || !Boolean.FALSE.equals(call.getResult())) return;
                    try { if (Dock.takes(call.thisObject, call.args[0])) call.setResult(true); }
                    catch (Throwable e) { Dock.fail("filter", e); }
                }
            });

            // Collapsing the shade folds whatever was opened from an icon.
            XposedBridge.hookMethod(XposedHelpers.findMethodExact(EXPANSION, loader, "onPanelExpansionChanged",
                    float.class, boolean.class, boolean.class, String.class, PANEL), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) {
                    try { if ((Float) call.args[0] == 0f && !(Boolean) call.args[1]) Dock.shadeClosed(); }
                    catch (Throwable e) { Dock.fail("closed", e); }
                }
            });

            // Last on purpose: docking only starts once a header has a bar to show the icons in.
            XposedBridge.hookMethod(XposedHelpers.findMethodExact(HEADER, loader, "onInit"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) {
                    if (call.hasThrowable()) return;
                    try { DockBar.attach((ViewGroup) call.thisObject); }
                    catch (Throwable e) { Dock.fail("header", e); }
                }
            });
            Log.i(Contract.TAG, Contract.VERSION + " hooks registered");
        } catch (Throwable e) { Dock.fail("hook", e); }
    }
}
