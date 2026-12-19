package com.reyz.floatwin;

import android.app.*;
import android.content.Intent;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class BubbleService extends Service {
  WindowManager wm;
  LinearLayout root, panel, list;
  WindowManager.LayoutParams p;
  boolean open = false, loaded = false, hinted = false;
  Handler h = new Handler(Looper.getMainLooper());

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public int onStartCommand(Intent in, int f, int id) {
    Notification.Builder nb;
    if (Build.VERSION.SDK_INT >= 26) {
      getSystemService(NotificationManager.class).createNotificationChannel(
          new NotificationChannel("fw", "Floating", NotificationManager.IMPORTANCE_LOW));
      nb = new Notification.Builder(this, "fw");
    } else nb = new Notification.Builder(this);
    startForeground(2, nb.setContentTitle("Bubble launcher aktif")
        .setSmallIcon(android.R.drawable.ic_menu_view).build());
    if (root == null) build();
    return START_STICKY;
  }

  int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

  void build() {
    wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        : WindowManager.LayoutParams.TYPE_PHONE;
    p = new WindowManager.LayoutParams(-2, -2, type,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
    p.gravity = Gravity.TOP | Gravity.START;
    p.x = 0; p.y = dp(200);

    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);

    View b = new View(this);
    GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
        new int[]{0xFF8A8A8A, 0xFF2A2A2A, 0xFF000000});
    g.setShape(GradientDrawable.OVAL);
    g.setStroke(dp(1), 0x55FFFFFF);
    b.setBackground(g);
    b.setElevation(dp(8));
    root.addView(b, new LinearLayout.LayoutParams(dp(54), dp(54)));

    panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL);
    GradientDrawable pg = new GradientDrawable();
    pg.setColor(0xF0101426); pg.setCornerRadius(dp(16)); pg.setStroke(dp(1), 0x446C5CE7);
    panel.setBackground(pg);
    panel.setPadding(dp(8), dp(8), dp(8), dp(8));
    TextView title = new TextView(this);
    title.setText("Launcher"); title.setTextColor(0xFFA29BFE); title.setTextSize(13);
    title.setTypeface(null, Typeface.BOLD);
    title.setPadding(dp(8), dp(4), 0, dp(4));
    panel.addView(title);
    ScrollView sv = new ScrollView(this);
    list = new LinearLayout(this);
    list.setOrientation(LinearLayout.VERTICAL);
    sv.addView(list);
    panel.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
    panel.setVisibility(View.GONE);
    LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(250), dp(320));
    pl.topMargin = dp(8);
    root.addView(panel, pl);

    addHeader("JENDELA WEB (jalan di semua HP)");
    addWeb("Google", "https://www.google.com");
    addWeb("YouTube", "https://m.youtube.com");
    addWeb("TikTok", "https://www.tiktok.com");
    addWeb("Instagram", "https://www.instagram.com");
    addWeb("Facebook", "https://m.facebook.com");
    addWeb("X", "https://x.com");
    addWeb("Claude", "https://claude.ai");

    final int[] d = new int[3];
    b.setOnTouchListener(new View.OnTouchListener() {
      public boolean onTouch(View v, MotionEvent e) {
        int a = e.getAction();
        if (a == MotionEvent.ACTION_DOWN) {
          d[0] = p.y; d[1] = (int) e.getRawY(); d[2] = 0;
        } else if (a == MotionEvent.ACTION_MOVE) {
          int dy = (int) e.getRawY() - d[1];
          if (Math.abs(dy) > dp(6)) d[2] = 1;
          if (d[2] == 1) { p.y = Math.max(0, d[0] + dy); wm.updateViewLayout(root, p); }
        } else if (a == MotionEvent.ACTION_UP && d[2] == 0) {
          toggle();
        }
        return true;
      }
    });
    wm.addView(root, p);
  }

  void addHeader(String s) {
    TextView t = new TextView(this);
    t.setText(s); t.setTextColor(0xFFA29BFE); t.setTextSize(11);
    t.setTypeface(null, Typeface.BOLD);
    t.setPadding(dp(8), dp(10), 0, dp(4));
    list.addView(t);
  }

  void addWeb(String name, final String url) {
    TextView tv = new TextView(this);
    tv.setText("🌐   " + name); tv.setTextColor(Color.WHITE); tv.setTextSize(14);
    tv.setPadding(dp(8), dp(10), dp(8), dp(10));
    tv.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) { openWeb(url); }
    });
    list.addView(tv);
  }

  void openWeb(String url) {
    Intent i = new Intent(this, FloatService.class);
    i.putExtra("url", url);
    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    close();
  }

  void toggle() {
    if (!loaded) { loaded = true; loadApps(); }
    if (!open) {
      open = true;
      int sh = getResources().getDisplayMetrics().heightPixels;
      int need = dp(54 + 8 + 320);
      if (p.y + need > sh) p.y = Math.max(0, sh - need);
      panel.setPivotY(0); panel.setScaleY(0f); panel.setAlpha(0f);
      panel.setVisibility(View.VISIBLE);
      wm.updateViewLayout(root, p);
      panel.animate().scaleY(1f).alpha(1f).setDuration(220).start();
    } else close();
  }

  void close() {
    open = false;
    panel.animate().scaleY(0f).alpha(0f).setDuration(180).withEndAction(new Runnable() {
      public void run() {
        try {
          panel.setVisibility(View.GONE);
          wm.updateViewLayout(root, p);
        } catch (Exception e) {}
      }
    }).start();
  }

  void loadApps() {
    new Thread(new Runnable() {
      public void run() {
        h.post(new Runnable() { public void run() { addHeader("APLIKASI HP (butuh freeform)"); } });
        final PackageManager pm = getPackageManager();
        Intent m = new Intent(Intent.ACTION_MAIN);
        m.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> rs = pm.queryIntentActivities(m, 0);
        Collections.sort(rs, new Comparator<ResolveInfo>() {
          public int compare(ResolveInfo a, ResolveInfo c) {
            return a.loadLabel(pm).toString().compareToIgnoreCase(c.loadLabel(pm).toString());
          }
        });
        for (ResolveInfo r : rs) {
          final String pkg = r.activityInfo.packageName;
          if (pkg.equals(getPackageName())) continue;
          final String name = r.loadLabel(pm).toString();
          final android.graphics.drawable.Drawable ic = r.loadIcon(pm);
          h.post(new Runnable() { public void run() { addRow(name, ic, pkg); } });
        }
      }
    }).start();
  }

  void addRow(String name, android.graphics.drawable.Drawable ic, final String pkg) {
    LinearLayout row = new LinearLayout(this);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(8), dp(6), dp(8), dp(6));
    ImageView iv = new ImageView(this);
    iv.setImageDrawable(ic);
    row.addView(iv, new LinearLayout.LayoutParams(dp(34), dp(34)));
    TextView tv = new TextView(this);
    tv.setText(name); tv.setTextColor(Color.WHITE); tv.setTextSize(14); tv.setSingleLine(true);
    tv.setPadding(dp(12), 0, 0, 0);
    row.addView(tv);
    row.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) { openApp(pkg); }
    });
    list.addView(row);
  }

  void openApp(String pkg) {
    Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
    if (i == null) return;
    if (!hinted) {
      hinted = true;
      try {
        int ff = Settings.Global.getInt(getContentResolver(), "enable_freeform_support", 0);
        if (ff == 0) Toast.makeText(this,
            "Aktifin jendela freeform di Opsi Developer biar kebuka mengambang",
            Toast.LENGTH_LONG).show();
      } catch (Throwable t) {}
    }
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    Bundle b = null;
    try {
      ActivityOptions o = ActivityOptions.makeBasic();
      try { ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class).invoke(o, 5); }
      catch (Throwable t) {}
      android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
      int l = dm.widthPixels / 8, tp = dm.heightPixels / 6;
      o.setLaunchBounds(new Rect(l, tp, l + dm.widthPixels * 3 / 4, tp + dm.heightPixels / 2));
      b = o.toBundle();
    } catch (Throwable t) {}
    try { startActivity(i, b); }
    catch (Exception e) { Toast.makeText(this, "Gagal buka app", Toast.LENGTH_SHORT).show(); }
    close();
  }

  @Override public void onDestroy() {
    if (root != null) { wm.removeView(root); root = null; }
    super.onDestroy();
  }
}
