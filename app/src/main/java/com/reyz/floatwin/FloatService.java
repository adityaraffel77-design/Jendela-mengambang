package com.reyz.floatwin;

import android.app.*;
import android.content.Intent;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;

public class FloatService extends Service {
  WindowManager wm;
  LinearLayout root;
  WindowManager.LayoutParams p;
  WebView web;

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public int onStartCommand(Intent in, int f, int id) {
    Notification.Builder nb;
    if (Build.VERSION.SDK_INT >= 26) {
      getSystemService(NotificationManager.class).createNotificationChannel(
          new NotificationChannel("fw", "Floating", NotificationManager.IMPORTANCE_LOW));
      nb = new Notification.Builder(this, "fw");
    } else nb = new Notification.Builder(this);
    startForeground(1, nb.setContentTitle("Jendela mengambang aktif")
        .setSmallIcon(android.R.drawable.ic_menu_view).build());
    String url = in != null ? in.getStringExtra("url") : null;
    if (url == null) url = "https://www.google.com";
    if (root == null) build(url); else web.loadUrl(url);
    return START_STICKY;
  }

  int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

  void build(String url) {
    wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        : WindowManager.LayoutParams.TYPE_PHONE;
    p = new WindowManager.LayoutParams(dp(280), dp(380), type,
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, android.graphics.PixelFormat.TRANSLUCENT);
    p.gravity = Gravity.TOP | Gravity.START;
    p.x = dp(30); p.y = dp(100);
    p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;

    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Color.parseColor("#0f1220"));

    LinearLayout bar = new LinearLayout(this);
    bar.setBackgroundColor(Color.parseColor("#6c5ce7"));
    bar.setGravity(Gravity.CENTER_VERTICAL);
    TextView t = new TextView(this);
    t.setText("  APK by Reyz"); t.setTextColor(Color.WHITE);
    bar.addView(t, new LinearLayout.LayoutParams(0, dp(36), 1));
    TextView min = btn("—"), x = btn("✕");
    bar.addView(min); bar.addView(x);
    root.addView(bar);

    web = new WebView(this);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.setWebViewClient(new WebViewClient());
    web.loadUrl(url);
    root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));

    TextView rs = new TextView(this);
    rs.setText("◢  "); rs.setTextColor(Color.WHITE); rs.setGravity(Gravity.END);
    root.addView(rs, new LinearLayout.LayoutParams(-1, dp(24)));

    final int[] d = new int[4];
    bar.setOnTouchListener(new View.OnTouchListener() {
      public boolean onTouch(View v, MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
          d[0] = p.x; d[1] = p.y; d[2] = (int) e.getRawX(); d[3] = (int) e.getRawY();
        } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
          p.x = d[0] + (int) e.getRawX() - d[2];
          p.y = d[1] + (int) e.getRawY() - d[3];
          wm.updateViewLayout(root, p);
        }
        return true;
      }
    });
    rs.setOnTouchListener(new View.OnTouchListener() {
      public boolean onTouch(View v, MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
          d[0] = p.width; d[1] = p.height; d[2] = (int) e.getRawX(); d[3] = (int) e.getRawY();
        } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
          p.width = Math.max(dp(160), d[0] + (int) e.getRawX() - d[2]);
          p.height = Math.max(dp(160), d[1] + (int) e.getRawY() - d[3]);
          wm.updateViewLayout(root, p);
        }
        return true;
      }
    });
    final int fullH = p.height;
    final boolean[] mini = {false};
    min.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) {
        mini[0] = !mini[0];
        web.setVisibility(mini[0] ? View.GONE : View.VISIBLE);
        p.height = mini[0] ? WindowManager.LayoutParams.WRAP_CONTENT : fullH;
        wm.updateViewLayout(root, p);
      }
    });
    x.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) { stopSelf(); }
    });
    wm.addView(root, p);
  }

  TextView btn(String s) {
    TextView b = new TextView(this);
    b.setText(s); b.setTextColor(Color.WHITE); b.setTextSize(18);
    b.setGravity(Gravity.CENTER);
    b.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(36)));
    return b;
  }

  @Override public void onDestroy() {
    if (root != null) { wm.removeView(root); web.destroy(); root = null; }
    super.onDestroy();
  }
}
