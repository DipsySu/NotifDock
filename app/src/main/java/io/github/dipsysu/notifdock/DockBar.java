package io.github.dipsysu.notifdock;

import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.Layout;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XposedHelpers;

/**
 * The icons to the right of the shade clock. A direct child of the header, placed before every frame
 * from the clock's current position, scale and transparency, so it moves and fades with the clock.
 */
final class DockBar extends FrameLayout implements ViewTreeObserver.OnPreDrawListener {
    static final class Item {
        final String target;
        final StatusBarNotification sbn;
        final boolean opened;
        Item(String target, StatusBarNotification sbn, boolean opened) {
            this.target = target; this.sbn = sbn; this.opened = opened;
        }
    }

    private static final String ATTACHED = "notifdock";
    private final ViewGroup header;
    private TextView clock;
    private View settings;
    private final float density;
    private final Rect digit = new Rect();
    private List<Item> items = new ArrayList<>();
    private String shown = "";
    private int room, tall;
    private float fontScale, openScale = 1;
    private boolean broken;

    static void attach(ViewGroup header) {
        DockBar bar = (DockBar) XposedHelpers.getAdditionalInstanceField(header, ATTACHED);
        if (bar == null) {
            bar = new DockBar(header);
            XposedHelpers.setAdditionalInstanceField(header, ATTACHED, bar);
        }
        // onInit runs again after a theme, font or density change, which may have emptied the header.
        if (bar.getParent() == null) header.addView(bar, new FrameLayout.LayoutParams(0, 0));
    }

    private DockBar(ViewGroup header) {
        super(header.getContext());
        this.header = header;
        density = getResources().getDisplayMetrics().density;
        setPivotX(0);
        setPivotY(0);
        setVisibility(INVISIBLE);
        setClipChildren(false);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(this);
        if (!broken) Dock.add(this, getContext());
    }

    @Override protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(this);
        Dock.remove(this);
        super.onDetachedFromWindow();
    }

    String state() {
        return "[attached=" + isAttachedToWindow()
                + " header=" + header.getWidth() + "x" + header.getHeight() + " clock=" + (clock == null ? "none" : clock.isAttachedToWindow() + "/" + (clock.getLayout() != null))
                + " room=" + room + "x" + tall + " open=" + openScale + " scale=" + (clock == null ? 0 : clock.getScaleX()) + " icons=" + getChildCount() + " visible=" + isShown()
                + " alpha=" + getAlpha() + " at=" + getTranslationX() + "," + getTranslationY()
                + " size=" + getWidth() + "x" + getHeight() + "]";
    }

    /** How many icons fit, 0 until the clock has been laid out. */
    int capacity() {
        int[] most = room <= 0 ? null : Rules.grid(99, room, tall, density);
        return most == null ? 0 : 2 * most[2];
    }

    void show(List<Item> next) {
        items = next;
        rebuild();
    }

    @Override public boolean onPreDraw() {
        if (broken) return true;
        try { follow(); }
        catch (Throwable e) {
            // Give the notifications back rather than fail on every frame.
            broken = true;
            Dock.fail("frame", e);
            setVisibility(INVISIBLE);
            Dock.remove(this);
        }
        return true;
    }

    /** The header swaps its children when it is inflated again, so the views are looked up when they go stale. */
    private boolean find() {
        if (clock != null && settings != null && clock.isAttachedToWindow() && settings.isAttachedToWindow()) return true;
        clock = (TextView) XposedHelpers.callMethod(header, "getClockView");
        settings = (View) XposedHelpers.callMethod(header, "getSettingsButton");
        return clock != null && settings != null && clock.isAttachedToWindow() && settings.isAttachedToWindow();
    }

    private void follow() {
        if (!find()) {
            if (getVisibility() != INVISIBLE) setVisibility(INVISIBLE);
            return;
        }
        Layout text = clock.getLayout();
        if (text == null || header.getWidth() == 0) return;
        // The clock is laid out at status bar size and drawn enlarged. Everything is measured against
        // the enlargement of the open shade, so the icons keep their real size there.
        float open = openScale(), scale = clock.getScaleX(), ratio = scale / open;
        float end = clock.getTotalPaddingLeft() + text.getLineRight(0) - clock.getPivotX();
        int[] from = new int[2], to = new int[2];
        offset(clock, from);
        offset(settings, to);
        int width = Math.round(to[0] - from[0] - clock.getPivotX() - end * open - 24 * density);
        int height = Math.round(clock.getHeight() * open);
        if (width != room || height != tall) {
            room = width;
            tall = height;
            Dock.measure();
            rebuild();
        }

        float alpha = getChildCount() == 0 ? 0 : 1, x = 0, y = 0;
        for (View v = clock; v != header; ) {
            if (v.getVisibility() != VISIBLE) alpha = 0;
            alpha *= v.getAlpha() * v.getTransitionAlpha();
            x += v.getLeft() + v.getTranslationX();
            y += v.getTop() + v.getTranslationY();
            ViewParent p = v.getParent();
            if (!(p instanceof View)) { alpha = 0; break; }
            v = (View) p;
            x -= v.getScrollX();
            y -= v.getScrollY();
        }
        int visibility = alpha > 0.01f ? VISIBLE : INVISIBLE;
        if (getVisibility() != visibility) setVisibility(visibility);
        if (visibility != VISIBLE) return;
        clock.getPaint().getTextBounds("0", 0, 1, digit);
        float middle = clock.getBaseline() + digit.exactCenterY() - clock.getPivotY();
        setAlpha(alpha);
        setScaleX(ratio);
        setScaleY(ratio);
        setTranslationX(x + clock.getPivotX() + end * scale + 14 * density * ratio - getLeft());
        setTranslationY(y + clock.getPivotY() + middle * scale - getHeight() / 2f * ratio - getTop());
    }

    /** The clock's scale once the shade is open: what OplusSimpleQSFakeController animates it to. */
    private float openScale() {
        Resources r = getResources();
        float font = r.getConfiguration().fontScale;
        if (font != fontScale) {
            fontScale = font;
            Object controller = XposedHelpers.callMethod(header, "getQsFakeController");
            openScale = Math.max(1, XposedHelpers.getFloatField(controller, "clockScaleFactor") + font);
        }
        return openScale;
    }

    /** Position inside the header by layout alone, without any running animation. */
    private void offset(View v, int[] out) {
        out[0] = out[1] = 0;
        while (v != header) {
            out[0] += v.getLeft();
            out[1] += v.getTop();
            if (!(v.getParent() instanceof View)) return;
            v = (View) v.getParent();
        }
    }

    private void rebuild() {
        int[] grid = items.isEmpty() || room <= 0 ? null : Rules.grid(items.size(), room, tall, density);
        StringBuilder key = new StringBuilder();
        if (grid != null) {
            key.append(grid[0]).append('/').append(grid[2]);
            for (Item i : items) key.append(' ').append(i.target).append(i.opened);
        }
        if (key.toString().equals(shown)) return;
        shown = key.toString();
        removeAllViews();
        int width = 0, height = 0;
        if (grid != null) {
            int size = grid[0], gap = grid[1], rowGap = Math.round(4 * density);
            for (int i = 0; i < items.size() && i < 2 * grid[2]; i++) {
                View icon = icon(items.get(i), size);
                FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(size, size);
                at.leftMargin = i % grid[2] * (size + gap);
                at.topMargin = i / grid[2] * (size + rowGap);
                addView(icon, at);
                width = Math.max(width, at.leftMargin + size);
                height = at.topMargin + size;
            }
        }
        ViewGroup.LayoutParams p = getLayoutParams();
        p.width = width;
        p.height = height;
        setLayoutParams(p);
        invalidate();
    }

    private View icon(Item item, int size) {
        ImageView v = new ImageView(getContext());
        String special = Contract.specialLabel(item.target);
        Drawable d = null;
        if (special == null) {
            try { d = Dock.appIcon(item.target); } catch (Exception e) { Dock.fail("icon", e); }
        }
        boolean app = d != null;
        if (!app) {
            // System senders have no app icon of their own, so the notification's icon stands in.
            try { d = item.sbn.getNotification().getSmallIcon().loadDrawable(getContext()); }
            catch (Exception e) { Dock.fail("glyph", e); }
        }
        if (d != null && !app && !coloured(d)) {
            // A plain glyph: white, on a tile in the notification's colour.
            d = d.mutate();
            d.setTint(Color.WHITE);
            int color = item.sbn.getNotification().color;
            GradientDrawable tile = new GradientDrawable();
            tile.setColor(color == 0 ? 0xff0a7bff : color | 0xff000000);
            v.setBackground(tile);
            int inset = Math.round(size * .18f);
            v.setPadding(inset, inset, inset, inset);
        }
        v.setImageDrawable(d);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getWidth() * .27f);
            }
        });
        // Dimmed while its notifications are back in the list.
        v.setAlpha(item.opened ? .45f : 1f);
        v.setContentDescription(Dock.label(item.target) + (item.opened ? "，收起通知" : "，展开通知"));
        v.setOnClickListener(x -> {
            x.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
            Dock.toggle(item.target);
        });
        if (special == null) v.setOnLongClickListener(x -> openSettings(item.target));
        return v;
    }

    /** ColorOS uses finished, coloured tiles as small icons. A tint would turn those into a blank square. */
    private static boolean coloured(Drawable d) {
        Bitmap probe = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, 24, 24);
        d.draw(new Canvas(probe));
        for (int i = 0; i < 24 * 24; i++) {
            int c = probe.getPixel(i % 24, i / 24);
            int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
            if (Color.alpha(c) > 60 && Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 24) return true;
        }
        return false;
    }

    private boolean openSettings(String pkg) {
        try {
            getContext().startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            getContext().sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
        } catch (Exception e) { Dock.fail("settings", e); }
        return true;
    }
}
