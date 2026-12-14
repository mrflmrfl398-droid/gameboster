package com.example.gamebooster;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayDeque;
import java.util.List;

/** Presses "Force stop" on each app's settings page while a boost is running. */
public class StopService extends AccessibilityService {
    static StopService instance;
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean running, confirming;
    private int tries;
    private String launcher = "";

    void start(List<String> apps, String home) {
        queue.clear();
        queue.addAll(apps);
        launcher = home;
        next();
    }

    private void next() {
        handler.removeCallbacksAndMessages(null);
        confirming = false;
        tries = 0;
        String pkg = queue.poll();
        if (pkg == null) {
            running = false;
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            return;
        }
        running = true;
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        // Wait for the new page, so the previous app's page is never read by mistake
        handler.postDelayed(this::step, 900);
    }

    private void step() {
        if (++tries > 8) {
            next();
            return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && root.getPackageName() != null
                && root.getPackageName().toString().contains("settings")
                || root != null && confirming) {
            if (!confirming) {
                AccessibilityNodeInfo stop = find(root, "Force stop");
                if (stop != null && !stop.isEnabled()) {
                    next();
                    return;
                }
                if (stop != null && stop.performAction(AccessibilityNodeInfo.ACTION_CLICK)) confirming = true;
            } else {
                List<AccessibilityNodeInfo> ok = root.findAccessibilityNodeInfosByViewId("android:id/button1");
                if (!ok.isEmpty() && ok.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    handler.postDelayed(this::next, 500);
                    return;
                }
            }
        }
        handler.postDelayed(this::step, 400);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        // Pressing Home cancels the boost
        if (running && e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && e.getPackageName() != null && e.getPackageName().toString().equals(launcher)) {
            running = false;
            queue.clear();
            handler.removeCallbacksAndMessages(null);
        }
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo root, String text) {
        for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(text)) {
            for (AccessibilityNodeInfo c = n; c != null; c = c.getParent()) {
                if (c.isClickable()) return c;
            }
        }
        return null;
    }

    @Override protected void onServiceConnected() { instance = this; }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() { instance = null; super.onDestroy(); }
}
