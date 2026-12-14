package com.example.gamebooster;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

public class MainActivity extends Activity {
    private static final int BG = 0xFF0B0F1A, CARD = 0xFF161C2D, MUTED = 0xFF8B93A7;
    private static final int PURPLE = 0xFF7C3AED, CYAN = 0xFF06B6D4;
    private SharedPreferences prefs;
    private TextView ramText, tempText, pingText, dndButton;
    private ProgressBar ramBar;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("booster", MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        LinearLayout root = column();
        root.setPadding(dp(20), dp(24), dp(20), dp(24));

        TextView title = text("GAME BOOSTER", 24, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.15f);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView boost = text("⚡\nBOOST", 30, Color.WHITE);
        boost.setTypeface(Typeface.DEFAULT_BOLD);
        boost.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{PURPLE, CYAN});
        circle.setShape(GradientDrawable.OVAL);
        circle.setStroke(dp(8), 0x337C3AED);
        boost.setBackground(circle);
        boost.setElevation(dp(12));
        boost.setOnClickListener(v -> {
            v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(100)
                    .withEndAction(() -> v.animate().scaleX(1).scaleY(1).setDuration(150));
            boost();
        });
        LinearLayout.LayoutParams round = new LinearLayout.LayoutParams(dp(180), dp(180));
        round.gravity = Gravity.CENTER_HORIZONTAL;
        round.setMargins(0, dp(28), 0, dp(28));
        root.addView(boost, round);

        LinearLayout ramCard = card();
        ramText = text("", 16, Color.WHITE);
        ramCard.addView(ramText);
        ramBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        ramBar.setProgressTintList(ColorStateList.valueOf(CYAN));
        ramCard.addView(ramBar, new LinearLayout.LayoutParams(-1, dp(14)));
        root.addView(ramCard);

        LinearLayout row = new LinearLayout(this);
        tempText = text("", 16, Color.WHITE);
        pingText = text("Ping test\nTap karanna", 16, Color.WHITE);
        LinearLayout temp = card();
        temp.addView(tempText);
        LinearLayout ping = card();
        ping.addView(pingText);
        ping.setOnClickListener(v -> ping());
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -1, 1);
        half.setMargins(0, 0, dp(12), 0);
        row.addView(temp, half);
        row.addView(ping, new LinearLayout.LayoutParams(0, -1, 1));
        root.addView(row, spaced());

        dndButton = button("", v -> toggleDnd());
        root.addView(dndButton, spaced());
        root.addView(button("Close nokarana apps", v -> chooseProtected()), spaced());
        root.addView(button("Animation speed adu karanna (Developer options)",
                v -> open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)), spaced());

        TextView gamesTitle = text("MY GAMES", 14, MUTED);
        gamesTitle.setPadding(0, dp(12), 0, dp(4));
        root.addView(gamesTitle);
        boolean any = false;
        TreeMap<String, ApplicationInfo> apps = launcherApps();
        for (String name : apps.keySet()) {
            ApplicationInfo info = apps.get(name);
            boolean game = info.category == ApplicationInfo.CATEGORY_GAME
                    || (info.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
            if (!game) continue;
            any = true;
            String label = info.loadLabel(getPackageManager()).toString();
            root.addView(button("▶  " + label, v -> play(info.packageName)), spaced());
        }
        if (!any) root.addView(text("Games hambune na", 14, MUTED));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.addView(root);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        showStats();
    }

    /** User-installed apps that have a launcher icon. */
    private TreeMap<String, ApplicationInfo> launcherApps() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        TreeMap<String, ApplicationInfo> apps = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(i, 0)) {
            ApplicationInfo info = r.activityInfo.applicationInfo;
            if ((info.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (info.packageName.equals(getPackageName())) continue;
            apps.put(info.loadLabel(getPackageManager()) + " (" + info.packageName + ")", info);
        }
        return apps;
    }

    private String homePackage() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo r = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        return r == null ? "" : r.activityInfo.packageName;
    }

    /** Everything except the launcher, the keyboard, protected apps and already stopped apps. */
    private List<String> targets() {
        Set<String> keep = prefs.getStringSet("keep", new HashSet<>());
        String keyboard = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        String home = homePackage();
        List<String> list = new ArrayList<>();
        for (ApplicationInfo info : launcherApps().values()) {
            String pkg = info.packageName;
            if ((info.flags & ApplicationInfo.FLAG_STOPPED) != 0 || keep.contains(pkg)) continue;
            if (pkg.equals(home) || (keyboard != null && keyboard.startsWith(pkg + "/"))) continue;
            list.add(pkg);
        }
        return list;
    }

    private void killBackground(List<String> apps) {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        for (String pkg : apps) am.killBackgroundProcesses(pkg);
    }

    private void boost() {
        List<String> apps = targets();
        if (apps.isEmpty()) {
            toast("Close karanna apps na");
        } else if (Build.VERSION.SDK_INT < 34) {
            killBackground(apps);
            toast("Boost kala");
            showStats();
        } else if (StopService.instance != null) {
            StopService.instance.start(apps, homePackage());
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Permission ekak one")
                    .setMessage("Android 14+ wala apps close karanna 'Game Booster Auto Stop' Accessibility service eka ON karanna.")
                    .setPositiveButton("Settings", (d, w) -> open(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    .setNegativeButton("Epa", null)
                    .show();
        }
    }

    private void play(String pkg) {
        if (Build.VERSION.SDK_INT < 34) {
            List<String> apps = targets();
            apps.remove(pkg);
            killBackground(apps);
        }
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) startActivity(i);
    }

    private void chooseProtected() {
        TreeMap<String, ApplicationInfo> apps = launcherApps();
        String[] names = new String[apps.size()];
        String[] pkgs = new String[apps.size()];
        boolean[] on = new boolean[apps.size()];
        Set<String> keep = new HashSet<>(prefs.getStringSet("keep", new HashSet<>()));
        int n = 0;
        for (ApplicationInfo info : apps.values()) {
            names[n] = info.loadLabel(getPackageManager()).toString();
            pkgs[n] = info.packageName;
            on[n] = keep.contains(pkgs[n]);
            n++;
        }
        new AlertDialog.Builder(this)
                .setTitle("Close nokarana apps")
                .setMultiChoiceItems(names, on, (d, i, checked) -> {
                    if (checked) keep.add(pkgs[i]); else keep.remove(pkgs[i]);
                })
                .setPositiveButton("Save", (d, w) -> prefs.edit().putStringSet("keep", keep).apply())
                .show();
    }

    private void toggleDnd() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (!nm.isNotificationPolicyAccessGranted()) {
            open(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
            return;
        }
        boolean off = nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL;
        nm.setInterruptionFilter(off ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                : NotificationManager.INTERRUPTION_FILTER_ALL);
        dndButton.postDelayed(this::showStats, 300);
    }

    private void ping() {
        pingText.setText("Ping...\n ");
        new Thread(() -> {
            String result;
            long start = System.currentTimeMillis();
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress("1.1.1.1", 443), 3000);
                result = "Ping\n" + (System.currentTimeMillis() - start) + " ms";
            } catch (Exception e) {
                result = "Ping\nNet na";
            }
            String shown = result;
            runOnUiThread(() -> pingText.setText(shown));
        }).start();
    }

    private void showStats() {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);
        int used = (int) (100 - m.availMem * 100 / m.totalMem);
        ramText.setText("RAM  " + used + "% used  •  " + m.availMem / 1048576 + " MB free");
        ramBar.setProgress(used);
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        float t = battery == null ? 0 : battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        tempText.setText("Temperature\n" + t + " °C");
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean dnd = nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
        dndButton.setText("Game mode (Do Not Disturb): " + (dnd ? "ON" : "OFF"));
    }

    private void open(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            toast("Me phone eke e setting eka open karanna baha");
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private GradientDrawable rounded() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setCornerRadius(dp(16));
        return d;
    }

    private LinearLayout card() {
        LinearLayout c = column();
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(rounded());
        return c;
    }

    private TextView button(String s, View.OnClickListener action) {
        TextView b = text(s, 15, Color.WHITE);
        b.setPadding(dp(16), dp(16), dp(16), dp(16));
        b.setBackground(rounded());
        b.setOnClickListener(action);
        return b;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(12), 0, 0);
        return p;
    }
}
