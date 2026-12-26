package com.reelmeter;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedDeque;

public class ReelService extends AccessibilityService {
    static final ConcurrentLinkedDeque<String> LOG = new ConcurrentLinkedDeque<>();
    // Mismo orden que NAMES en index.html
    private static final String[] APPS = {"com.instagram.android", "com.facebook.katana",
            "com.google.android.youtube", "com.twitter.android"};
    private static final String[] TAGS = {"IG", "FB", "YT", "X"};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AccessibilityNodeInfo pager;
    private TextView bubble;
    private int current = -1, last;
    private long row = -1, lastCount;

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        int app = Arrays.asList(APPS).indexOf(String.valueOf(e.getPackageName()));
        AccessibilityNodeInfo node = e.getSource();
        if (app < 0 || node == null) return;
        String id = String.valueOf(node.getViewIdResourceName());
        id = id.substring(id.indexOf('/') + 1);
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        int height = r.height() * 100 / getResources().getDisplayMetrics().heightPixels;
        int i = e.getFromIndex();
        // IG y YouTube por identificador; Facebook y X por forma de pantalla
        boolean reel = app == 0 ? id.contains("clips_viewer")
                : app == 2 ? id.contains("reel") : isFullPage(node, r);
        String result;
        if (!reel) result = "no es reel";
        else if (height < 70) result = "muy pequeño";
        else if (i < 0 || i != e.getToIndex()) result = "en transición";
        else if (Build.VERSION.SDK_INT >= 28 && e.getScrollDeltaX() != 0 && e.getScrollDeltaY() == 0)
            result = "horizontal";
        else result = track(app, node, i) ? "CONTADO" : "sin cambio";
        LOG.addFirst(TAGS[app] + " id=" + id + " " + e.getClassName() + " " + i + "-"
                + e.getToIndex() + " " + height + "% " + result);
        while (LOG.size() > 40) LOG.pollLast();
    }

    private boolean isFullPage(AccessibilityNodeInfo node, Rect pagerBounds) {
        Rect page = new Rect();
        for (int k = 0; k < node.getChildCount(); k++) {
            AccessibilityNodeInfo child = node.getChild(k);
            if (child == null) continue;
            child.getBoundsInScreen(page);
            if (page.height() >= pagerBounds.height() * 0.9f) return true;
        }
        return false;
    }

    private boolean track(int app, AccessibilityNodeInfo node, int i) {
        boolean entering = current != app;
        boolean swiped = entering ? i > 0 : i > last;
        current = app;
        last = i;
        pager = node;
        if (entering) {
            row = -1;
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, 1000);
            showBubble();
        }
        long now = SystemClock.elapsedRealtime();
        if (!swiped || now - lastCount < 300) return false;
        lastCount = now;
        row = Db.get(this).add(app);
        if (bubble != null) bubble.setText(String.valueOf(Db.get(this).today()));
        Widget.refresh(this);
        return true;
    }

    // Suma tiempo mientras el visor siga en pantalla
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            String top = root == null ? "" : String.valueOf(root.getPackageName());
            boolean watching = ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive()
                    && (top.equals(APPS[current]) || top.equals(getPackageName()))
                    && pager.refresh() && pager.isVisibleToUser();
            if (!watching) { end(); return; }
            if (row >= 0) Db.get(ReelService.this).addTime(row, 1000);
            handler.postDelayed(this, 1000);
        }
    };

    private void showBubble() {
        if (bubble != null || !getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("bubble", true)) return;
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        TextView v = new TextView(this);
        v.setText(String.valueOf(Db.get(this).today()));
        v.setTextColor(0xFF17122B);
        v.setTextSize(18);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.CENTER);
        v.setMinWidth(130);
        v.setPadding(32, 24, 32, 24);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEEF4F0FF);
        bg.setCornerRadius(999);
        v.setBackground(bg);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = 24;
        p.y = 220;
        v.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            @Override public boolean onTouch(View view, MotionEvent m) {
                if (m.getAction() == MotionEvent.ACTION_DOWN) {
                    dx = p.x - m.getRawX();
                    dy = p.y - m.getRawY();
                } else if (m.getAction() == MotionEvent.ACTION_MOVE) {
                    p.x = (int) (m.getRawX() + dx);
                    p.y = (int) (m.getRawY() + dy);
                    wm.updateViewLayout(view, p);
                }
                return true;
            }
        });
        wm.addView(v, p);
        bubble = v;
    }

    private void end() {
        handler.removeCallbacks(tick);
        current = -1;
        row = -1;
        if (bubble != null) ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(bubble);
        bubble = null;
    }

    @Override public boolean onUnbind(Intent intent) { end(); return super.onUnbind(intent); }
    @Override public void onInterrupt() { }
}
