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
    final LinearLayout root;
    final WindowManager.LayoutParams p;
    final WebView web;

    Win(String url, int idx) {
    int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        : WindowManager.LayoutParams.TYPE_PHONE;
    p = new WindowManager.LayoutParams(dp(290), dp(390), type,
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, android.graphics.PixelFormat.TRANSLUCENT);
    p.gravity = Gravity.TOP | Gravity.START;
    p.x = dp(30) + idx * dp(24); p.y = dp(100) + idx * dp(44);
    p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;

    root = new LinearLayout(FloatService.this);
    root.setOrientation(LinearLayout.VERTICAL);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Color.parseColor("#0f1220"));
    bg.setCornerRadius(dp(18));
    bg.setStroke(dp(1), Color.parseColor("#446c5ce7"));
    root.setBackground(bg);
    root.setClipToOutline(true);
    root.setElevation(dp(12));

    LinearLayout bar = new LinearLayout(FloatService.this);
    GradientDrawable bb = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
        new int[]{Color.BLACK, Color.BLACK});
    bar.setBackground(bb);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    TextView t = new TextView(FloatService.this);
    t.setText("   ● APK by Reyz"); t.setTextColor(Color.WHITE); t.setTextSize(13);
    t.setSingleLine(true);
    t.setTypeface(null, android.graphics.Typeface.BOLD);
    bar.addView(t, new LinearLayout.LayoutParams(0, dp(40), 1));
    TextView min = btn("—"), x = btn("✕");
    bar.addView(min); bar.addView(x);
    root.addView(bar);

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
    holder.addView(web, new FrameLayout.LayoutParams(dp(290), dp(324)));
    root.addView(holder, new LinearLayout.LayoutParams(-1, 0, 1));

    TextView rs = new TextView(FloatService.this);
    rs.setText("◢  "); rs.setTextColor(Color.parseColor("#a29bfe")); rs.setGravity(Gravity.END);
    rs.setBackgroundColor(Color.parseColor("#0f1220"));
    // Tombol KIRIM + bar bawah
    LinearLayout bottom = new LinearLayout(FloatService.this);
    bottom.setBackgroundColor(Color.parseColor("#0f1220"));
    TextView send = new TextView(FloatService.this);
    send.setText("KIRIM ↑"); send.setTextColor(Color.WHITE); send.setTextSize(13);
    send.setGravity(Gravity.CENTER);
    send.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) {
        web.evaluateJavascript("(function(){"
            + "var bs=document.querySelectorAll('button');"
            + "for(var i=0;i<bs.length;i++){var l=(bs[i].getAttribute('aria-label')||'').toLowerCase();"
            + "if(l.indexOf('send')>=0||l.indexOf('kirim')>=0){bs[i].disabled=false;bs[i].click();return 'klik';}}"
            + "var e=document.querySelector('[contenteditable=true],textarea');"
            + "if(!e)return 'kosong';"
            + "if(e.form&&e.form.requestSubmit){e.form.requestSubmit();return 'form';}"
            + "e.focus();e.dispatchEvent(new KeyboardEvent('keydown',"
            + "{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true}));"
            + "return 'enter';})()", new ValueCallback<String>() {
          public void onReceiveValue(String r) {
            if (r == null || !r.contains("klik"))
              Toast.makeText(FloatService.this, "Tombol kirim web nggak ketemu (" + r + ")",
                  Toast.LENGTH_SHORT).show();
          }
        });
      }
    });
    bar.addView(send, 1, new LinearLayout.LayoutParams(dp(78), dp(40))); // di bar atas, biar nggak ketutup keyboard
    bottom.addView(rs, new LinearLayout.LayoutParams(0, dp(26), 1));
    root.addView(bottom, new LinearLayout.LayoutParams(-1, dp(26)));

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
          float sc = Math.min(1f, p.width / (float) dp(290));
          FrameLayout.LayoutParams wl = (FrameLayout.LayoutParams) web.getLayoutParams();
          wl.width = (int) (p.width / sc);
          wl.height = Math.max(dp(324), (int) ((p.height - dp(66)) / sc));
          web.setLayoutParams(wl);
          web.setScaleX(sc);
          web.setScaleY(sc);
        }
        return true;
      }
    });
    final int[] fullH = {p.height};
    final boolean[] mini = {false};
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
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) holder.getLayoutParams();
        if (mini[0]) {
          fullH[0] = p.height;
          lp.height = holder.getHeight();
          lp.weight = 0;
          p.height = dp(40);
        } else {
          lp.height = 0;
          lp.weight = 1;
          p.height = fullH[0];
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
    b.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(40)));
    return b;
  }

  @Override public void onDestroy() {
    for (Win w : wins) { wm.removeView(w.root); w.web.destroy(); }
    wins.clear();
    super.onDestroy();
  }
}
