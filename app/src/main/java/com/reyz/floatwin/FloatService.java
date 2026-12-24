package com.reyz.floatwin;

import android.app.*;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;

public class FloatService extends Service {
  WindowManager wm;
  static final int MAX = 3; // maksimal jendela
  final java.util.ArrayList<Win> wins = new java.util.ArrayList<Win>();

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
    wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    if (wins.size() < MAX) {
      wins.add(new Win(url, wins.size()));
    } else {
      wins.get(MAX - 1).web.loadUrl(url);
      Toast.makeText(this, "Maksimal 3 jendela, yang terakhir diganti", Toast.LENGTH_SHORT).show();
    }
    return START_STICKY;
  }

  int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

  class Win {
    final FrameLayout root;
    final WindowManager.LayoutParams p;
    final WebView web;

    Win(String url, int idx) {
    int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        : WindowManager.LayoutParams.TYPE_PHONE;
    p = new WindowManager.LayoutParams(dp(298), dp(398), type,
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, android.graphics.PixelFormat.TRANSLUCENT);
    p.gravity = Gravity.TOP | Gravity.START;
    p.x = dp(30) + idx * dp(24); p.y = dp(100) + idx * dp(44);
    p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;

    root = new FrameLayout(FloatService.this);
    final GradientDrawable bg = new GradientDrawable();
    bg.setColor(Color.parseColor("#0f1220"));
    bg.setCornerRadius(dp(16));
    bg.setStroke(dp(1), Color.parseColor("#66FFFFFF")); // garis tipis
    root.setBackground(bg);
    root.setClipToOutline(true);
    root.setPadding(dp(1), dp(1), dp(1), dp(1));
    root.setElevation(dp(12));

    final LinearLayout bar = new LinearLayout(FloatService.this);
    GradientDrawable bb = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
        new int[]{Color.parseColor("#99000000"), Color.parseColor("#99000000")});
    bar.setBackground(bb);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    TextView t = new TextView(FloatService.this);
    t.setText("   ● APK by Reyz"); t.setTextColor(Color.WHITE); t.setTextSize(13);
    t.setSingleLine(true);
    t.setTypeface(null, android.graphics.Typeface.BOLD);
    bar.addView(t, new LinearLayout.LayoutParams(0, dp(34), 1));
    TextView min = btn("—"), x = btn("✕");
    bar.addView(min); bar.addView(x);

    web = new WebView(FloatService.this) {
      // Anggap jendela selalu kelihatan, biar video nggak di-pause
      @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(View.VISIBLE);
      }
    };
    web.getSettings().setMediaPlaybackRequiresUserGesture(false);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        String u = r.getUrl().toString();
        if (u.startsWith("http://") || u.startsWith("https://")) return false;
        if (u.startsWith("intent:")) {
          try {
            Intent it = Intent.parseUri(u, Intent.URI_INTENT_SCHEME);
            String fb = it.getStringExtra("browser_fallback_url");
            if (fb != null) v.loadUrl(fb);
          } catch (Exception e) {}
        }
        return true;
      }
    });
    web.loadUrl(url);
    // Web ditaruh di wadah: pas jendela dikecilin, web di-zoom out (lebarnya tetap)
    final FrameLayout holder = new FrameLayout(FloatService.this);
    web.setPivotX(0);
    web.setPivotY(0);
    holder.addView(web, new FrameLayout.LayoutParams(dp(296), dp(396)));
    root.addView(holder, new FrameLayout.LayoutParams(-1, -1));
    root.addView(bar, new FrameLayout.LayoutParams(-1, dp(34), Gravity.TOP)); // menumpang di atas web

    // Bar bawah buat geser
    final LinearLayout bottom = new LinearLayout(FloatService.this);
    root.addView(bottom, new FrameLayout.LayoutParams(-1, dp(26), Gravity.BOTTOM));

    // Tombol muncul pas jendela disentuh, hilang sendiri setelah 3 detik
    final boolean[] mini = {false};
    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable hide = new Runnable() {
      public void run() {
        if (mini[0]) return;
        bar.setVisibility(View.INVISIBLE);
        bottom.setVisibility(View.INVISIBLE);
      }
    };
    web.setOnTouchListener(new View.OnTouchListener() {
      public boolean onTouch(View v, MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
          h.removeCallbacks(hide);
          bar.setVisibility(View.VISIBLE);
          bottom.setVisibility(View.VISIBLE);
        } else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
          h.postDelayed(hide, 3000);
        }
        return false; // sentuhan tetap diteruskan ke web
      }
    });
    h.postDelayed(hide, 3000);

    final int[] d = new int[4];
    View.OnTouchListener drag = new View.OnTouchListener() {
      public boolean onTouch(View v, MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
          d[0] = p.x; d[1] = p.y; d[2] = (int) e.getRawX(); d[3] = (int) e.getRawY();
        } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
          android.util.DisplayMetrics m = getResources().getDisplayMetrics();
          // dibatasi biar jendela nggak nyangkut di luar layar
          p.x = Math.max(0, Math.min(m.widthPixels - dp(80), d[0] + (int) e.getRawX() - d[2]));
          p.y = Math.max(0, Math.min(m.heightPixels - dp(80), d[1] + (int) e.getRawY() - d[3]));
          wm.updateViewLayout(root, p);
        }
        return true;
      }
    };
    bar.setOnTouchListener(drag);
    bottom.setOnTouchListener(drag);
    // Ubah ukuran cuma dari pojok kanan bawah
    TextView corner = new TextView(FloatService.this);
    corner.setText("\u25E2  ");
    corner.setTextColor(Color.WHITE);
    corner.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    bottom.addView(new View(FloatService.this), new LinearLayout.LayoutParams(0, dp(26), 1));
    bottom.addView(corner, new LinearLayout.LayoutParams(dp(80), dp(26)));
    corner.setOnTouchListener(new View.OnTouchListener() {
      int sx, sy, sw, sh;
      public boolean onTouch(View v, MotionEvent e) {
        int a = e.getAction();
        if (a == MotionEvent.ACTION_DOWN) {
          sx = (int) e.getRawX(); sy = (int) e.getRawY();
          sw = p.width; sh = p.height;
          h.removeCallbacks(hide);
          bg.setStroke(dp(4), Color.parseColor("#0A84FF"));
        } else if (a == MotionEvent.ACTION_MOVE) {
          android.util.DisplayMetrics m = getResources().getDisplayMetrics();
          p.width = Math.max(dp(180), Math.min(m.widthPixels, sw + (int) e.getRawX() - sx));
          p.height = Math.max(dp(180), Math.min(m.heightPixels - dp(48), sh + (int) e.getRawY() - sy));
          p.x = Math.max(0, Math.min(p.x, m.widthPixels - p.width));
          p.y = Math.max(0, Math.min(p.y, m.heightPixels - dp(48) - p.height));
          wm.updateViewLayout(root, p);
          int w = p.width - dp(2);
          float sc = Math.min(1f, w / (float) dp(296));
          FrameLayout.LayoutParams wl = (FrameLayout.LayoutParams) web.getLayoutParams();
          wl.width = (int) (w / sc);
          wl.height = (int) ((p.height - dp(2)) / sc);
          web.setLayoutParams(wl);
          web.setScaleX(sc);
          web.setScaleY(sc);
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
          bg.setStroke(dp(1), Color.parseColor("#66FFFFFF"));
          h.postDelayed(hide, 3000);
        }
        return true;
      }
    });
    final int[] fullH = {p.height};
    min.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) {
        mini[0] = !mini[0];
        // Kalau video lagi jalan lalu ke-pause pas dikecilin, play lagi otomatis
        web.evaluateJavascript(mini[0]
            ? "(function(){var v=document.querySelector('video');if(!v||v.paused)return;"
              + "window.__k=setInterval(function(){var a=document.querySelector('video');"
              + "if(a&&a.paused&&!a.ended)a.play();},300);})()"
            : "clearInterval(window.__k)", null);
        // Web tetap VISIBLE, cuma jendelanya yang dipendekin, biar video nggak pause
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) holder.getLayoutParams();
        if (mini[0]) {
          fullH[0] = p.height;
          lp.height = holder.getHeight();
          p.height = dp(36);
          h.removeCallbacks(hide);
          bar.setBackgroundColor(Color.BLACK);
          bottom.setVisibility(View.INVISIBLE);
        } else {
          lp.height = -1;
          p.height = fullH[0];
          bar.setBackgroundColor(Color.parseColor("#99000000"));
          bottom.setVisibility(View.VISIBLE);
          h.postDelayed(hide, 3000);
        }
        holder.setLayoutParams(lp);
        wm.updateViewLayout(root, p);
      }
    });
    x.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) { close(Win.this); }
    });
    wm.addView(root, p);
  }
  }

  void close(Win w) {
    if (!wins.remove(w)) return;
    wm.removeView(w.root);
    w.web.destroy();
    if (wins.isEmpty()) stopSelf();
  }

  TextView btn(String s) {
    TextView b = new TextView(this);
    b.setText(s); b.setTextColor(Color.WHITE); b.setTextSize(17);
    b.setGravity(Gravity.CENTER);
    b.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(34)));
    return b;
  }

  @Override public void onDestroy() {
    for (Win w : wins) { wm.removeView(w.root); w.web.destroy(); }
    wins.clear();
    super.onDestroy();
  }
}
