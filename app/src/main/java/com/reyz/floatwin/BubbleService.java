package com.reyz.floatwin;

import android.Manifest;
import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BubbleService extends Service {
  static final String[] FXN = {"Normal", "Anak", "Tinggi", "Berat", "Monster", "Robot",
      "Bapak", "Perempuan", "Bocil"};
  static final float[] FXR = {1f, 1.7f, 1.3f, 0.78f, 0.62f, 1f, 0.72f, 1.45f, 1.9f};
  static final boolean[] FXRING = {false, false, false, false, false, true, false, false, false};

  static class Fx {
    static final float W = 640f;
    float r = 1f;
    boolean ring = false;
    final float[] buf = new float[8192];
    int w = 0;
    float d1 = 0f, ph = 0f;
    void set(float ratio, boolean rm) { r = ratio; ring = rm; }
    float rd(float d) {
      float pos = w - d;
      if (pos < 0) pos += 8192f;
      int i = (int) pos;
      float f = pos - i;
      return buf[i & 8191] * (1f - f) + buf[(i + 1) & 8191] * f;
    }
    short process(short in) {
      float x = in / 32768f;
      buf[w] = x;
      float y = x;
      if (r != 1f) {
        float d2 = d1 + W / 2f;
        if (d2 >= W) d2 -= W;
        float g1 = (float) Math.sin(Math.PI * d1 / W);
        float g2 = (float) Math.sin(Math.PI * d2 / W);
        y = g1 * g1 * rd(d1) + g2 * g2 * rd(d2);
        d1 += 1f - r;
        if (d1 >= W) d1 -= W;
        else if (d1 < 0f) d1 += W;
      }
      if (ring) {
        ph += 0.0275f;
        if (ph > 6.2831853f) ph -= 6.2831853f;
        y *= 0.35f + 0.65f * (float) Math.sin(ph);
      }
      w = (w + 1) & 8191;
      if (y > 1f) y = 1f; else if (y < -1f) y = -1f;
      return (short) (y * 32767f);
    }
  }

  static class App { String label, pkg; Bitmap icon; }

  WindowManager wm;
  WindowManager.LayoutParams p;
  FrameLayout host, handle;
  LinearLayout exp, strip, panel, bodyBox, appsList;
  View vWeb, vVoice, vTimer, vApps;
  TextView liveBtn, recBtn, playBtn, timerTxt;
  TextView[] fxChips;
  boolean expanded = false;
  int fxSel = 0;
  volatile float fxR = 1f;
  volatile boolean fxRing = false, live = false, recording = false, playing = false;
  short[] recData = null;
  CountDownTimer cdt;
  final Handler h = new Handler(Looper.getMainLooper());

  @Override public IBinder onBind(Intent i) { return null; }

  int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

  boolean hasMic() {
    return Build.VERSION.SDK_INT < 23
        || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
  }

  void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

  GradientDrawable rounded(int color, int r) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(dp(r));
    return g;
  }

  GradientDrawable oval(int color) {
    GradientDrawable g = new GradientDrawable();
    g.setShape(GradientDrawable.OVAL);
    g.setColor(color);
    return g;
  }

  TextView tv(String s, int sp, int color) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(sp);
    t.setTextColor(color);
    return t;
  }

  GradientDrawable circle(boolean on) {
    GradientDrawable g = oval(on ? Color.WHITE : 0xFF161616);
    g.setStroke(dp(1), on ? Color.WHITE : 0x66FFFFFF);
    return g;
  }

  TextView chip(String s, boolean on) {
    TextView t = tv(s, 10, on ? Color.BLACK : Color.WHITE);
    t.setGravity(Gravity.CENTER);
    t.setBackground(circle(on));
    return t;
  }

  GridLayout.LayoutParams chipLp() {
    GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
    lp.width = dp(68);
    lp.height = dp(68);
    lp.setMargins(dp(4), dp(4), dp(4), dp(4));
    return lp;
  }

  void mono(View v) {
    ColorMatrix m = new ColorMatrix();
    m.setSaturation(0f);
    Paint pt = new Paint();
    pt.setColorFilter(new ColorMatrixColorFilter(m));
    v.setLayerType(View.LAYER_TYPE_HARDWARE, pt);
  }

  @Override public int onStartCommand(Intent in, int f, int id) {
    Notification.Builder nb;
    if (Build.VERSION.SDK_INT >= 26) {
      getSystemService(NotificationManager.class).createNotificationChannel(
          new NotificationChannel("fw", "Floating", NotificationManager.IMPORTANCE_LOW));
      nb = new Notification.Builder(this, "fw");
    } else nb = new Notification.Builder(this);
    Notification n = nb.setContentTitle("SmartBubble aktif")
        .setSmallIcon(android.R.drawable.ic_menu_view).build();
    if (Build.VERSION.SDK_INT >= 34) {
      int t = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
      if (hasMic()) t |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
      startForeground(2, n, t);
    } else if (Build.VERSION.SDK_INT >= 30 && hasMic()) {
      startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
    } else startForeground(2, n);
    if (host == null) build();
    return START_STICKY;
  }

  void build() {
    wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        : WindowManager.LayoutParams.TYPE_PHONE;
    p = new WindowManager.LayoutParams(-2, -2, type,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        PixelFormat.TRANSLUCENT);
    p.gravity = Gravity.TOP | Gravity.START;
    p.x = 0;
    p.y = dp(160);

    host = new FrameLayout(this);

    handle = new FrameLayout(this);
    View pill = new View(this);
    GradientDrawable pg = new GradientDrawable();
    pg.setColor(0xCCFFFFFF);
    float rr = dp(5);
    pg.setCornerRadii(new float[]{0, 0, rr, rr, rr, rr, 0, 0});
    pill.setBackground(pg);
    handle.addView(pill, new FrameLayout.LayoutParams(dp(7), dp(70), Gravity.START | Gravity.CENTER_VERTICAL));
    host.addView(handle, new FrameLayout.LayoutParams(dp(26), dp(96)));

    exp = new LinearLayout(this);
    exp.setOrientation(LinearLayout.HORIZONTAL);
    exp.setVisibility(View.GONE);
    strip = new LinearLayout(this);
    strip.setOrientation(LinearLayout.VERTICAL);
    strip.setGravity(Gravity.CENTER_HORIZONTAL);
    strip.setPadding(dp(8), dp(10), dp(8), dp(4));
    LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(62), -2);
    sl.setMargins(dp(6), 0, 0, 0);
    ScrollView stripScroll = new ScrollView(this);
    stripScroll.setVerticalScrollBarEnabled(false);
    stripScroll.setBackground(rounded(0xF2000000, 31));
    stripScroll.setClipToOutline(true);
    stripScroll.addView(strip);
    sl.height = dp(420);
    exp.addView(stripScroll, sl);
    panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setPadding(dp(12), dp(12), dp(12), dp(12));
    panel.setBackground(rounded(0xF5000000, 36));
    LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(272), -2);
    pl.setMargins(dp(8), 0, 0, 0);
    exp.addView(panel, pl);
    host.addView(exp, new FrameLayout.LayoutParams(-2, -2));

    final int[] d = new int[3];
    handle.setOnTouchListener(new View.OnTouchListener() {
      public boolean onTouch(View v, MotionEvent e) {
        int a = e.getAction();
        if (a == MotionEvent.ACTION_DOWN) {
          d[0] = p.y; d[1] = (int) e.getRawY(); d[2] = 0;
        } else if (a == MotionEvent.ACTION_MOVE) {
          int dy = (int) e.getRawY() - d[1];
          if (Math.abs(dy) > dp(6)) d[2] = 1;
          if (d[2] == 1) { p.y = Math.max(0, d[0] + dy); wm.updateViewLayout(host, p); }
        } else if (a == MotionEvent.ACTION_UP && d[2] == 0) {
          expand();
        }
        return true;
      }
    });
    host.setOnTouchListener(new View.OnTouchListener() {
      public boolean onTouch(View v, MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_OUTSIDE && expanded) collapse();
        return false;
      }
    });

    buildPanel();
    fillStrip();
    wm.addView(host, p);
  }

  void expand() {
    if (expanded) return;
    expanded = true;
    int sh = getResources().getDisplayMetrics().heightPixels;
    int need = dp(500);
    if (p.y + need > sh) p.y = Math.max(0, sh - need);
    handle.setVisibility(View.GONE);
    exp.setVisibility(View.VISIBLE);
    exp.setAlpha(0f);
    exp.setTranslationX(-dp(30));
    wm.updateViewLayout(host, p);
    exp.animate().alpha(1f).translationX(0f).setDuration(200).start();
  }

  void collapse() {
    if (!expanded) return;
    expanded = false;
    exp.animate().alpha(0f).translationX(-dp(30)).setDuration(150).withEndAction(new Runnable() {
      public void run() {
        try {
          exp.setVisibility(View.GONE);
          handle.setVisibility(View.VISIBLE);
          wm.updateViewLayout(host, p);
        } catch (Exception e) {}
      }
    }).start();
  }

  void buildPanel() {
    TextView title = tv("SMARTBUBBLE", 17, Color.WHITE);
    title.setGravity(Gravity.CENTER);
    title.setTypeface(null, Typeface.BOLD);
    title.setLetterSpacing(0.08f);
    panel.addView(title);

    GridLayout g = new GridLayout(this);
    g.setColumnCount(4);
    String[][] tl = {
      {"🎤", "Pengubah suara"}, {"⏰", "Timer"}, {"🌙", "Jangan ganggu"}, {"🌐", "Jendela web"},
      {"📱", "Semua app"}, {"🚫", "Tutup web"}, {"🏠", "Buka app"}, {"🌡", "Cek HP"}, {"❌", "Tutup"}
    };
    for (int i = 0; i < tl.length; i++) {
      final int k = i;
      View c = tool(k, tl[i][1], new View.OnClickListener() {
        public void onClick(View v) { onTool(k); }
      });
      GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
      lp.width = dp(62);
      lp.height = dp(72);
      g.addView(c, lp);
    }
    LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, -2);
    gl.topMargin = dp(8);
    panel.addView(g, gl);

    bodyBox = new LinearLayout(this);
    bodyBox.setPadding(dp(8), dp(8), dp(8), dp(8));
    bodyBox.setBackground(rounded(0xFF0D0D0D, 30));
    LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(170));
    bl.topMargin = dp(6);
    panel.addView(bodyBox, bl);
    showBody(webView());
  }

  // Ikon buatan sendiri, digambar di kotak 24x24
  View iconView(final int k) {
    return new View(this) {
      final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
      void line(Canvas c, float a, float b, float x, float y) { c.drawLine(a, b, x, y, pt); }
      @Override protected void onDraw(Canvas c) {
        float u = getWidth() / 40f;
        c.translate(8 * u, 8 * u);
        c.scale(u, u);
        pt.setColor(Color.WHITE);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(2f);
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeJoin(Paint.Join.ROUND);
        switch (k) {
          case 0: // mikrofon
            c.drawRoundRect(new RectF(9, 2, 15, 14), 3, 3, pt);
            c.drawArc(new RectF(5, 5, 19, 18), 0, 180, false, pt);
            line(c, 12, 18, 12, 22); line(c, 8, 22, 16, 22);
            break;
          case 1: // timer
            c.drawCircle(12, 14, 8, pt);
            line(c, 12, 14, 12, 9); line(c, 9, 2, 15, 2); line(c, 12, 2, 12, 6);
            break;
          case 2: { // bulan
            android.graphics.Path moon = new android.graphics.Path();
            moon.addCircle(11, 13, 9, android.graphics.Path.Direction.CW);
            android.graphics.Path cut = new android.graphics.Path();
            cut.addCircle(17, 8, 8, android.graphics.Path.Direction.CW);
            moon.op(cut, android.graphics.Path.Op.DIFFERENCE);
            c.drawPath(moon, pt);
            break;
          }
          case 3: // bola dunia
            c.drawCircle(12, 12, 10, pt);
            c.drawOval(new RectF(7, 2, 17, 22), pt);
            line(c, 2, 12, 22, 12);
            break;
          case 4: // semua app
            for (int x = 3; x <= 14; x += 11)
              for (int y = 3; y <= 14; y += 11)
                c.drawRoundRect(new RectF(x, y, x + 7, y + 7), 2, 2, pt);
            break;
          case 5: // tutup web
            c.drawRoundRect(new RectF(2, 4, 22, 20), 3, 3, pt);
            line(c, 2, 9, 22, 9); line(c, 9, 12, 15, 17); line(c, 15, 12, 9, 17);
            break;
          case 6: // rumah
            line(c, 2, 11, 12, 3); line(c, 12, 3, 22, 11);
            line(c, 5, 10, 5, 21); line(c, 5, 21, 19, 21); line(c, 19, 21, 19, 10);
            break;
          case 7: // suhu
            c.drawRoundRect(new RectF(9, 2, 15, 17), 3, 3, pt);
            c.drawCircle(12, 18, 4, pt);
            line(c, 12, 9, 12, 18);
            break;
          default: // tombol mati
            c.drawArc(new RectF(3, 4, 21, 22), -60, 300, false, pt);
            line(c, 12, 2, 12, 11);
        }
      }
    };
  }

  View tool(int ic, String label, View.OnClickListener l) {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setGravity(Gravity.CENTER_HORIZONTAL);
    View i = iconView(ic);
    i.setBackground(circle(false));
    c.addView(i, new LinearLayout.LayoutParams(dp(42), dp(42)));
    TextView t = tv(label, 10, 0xFFCFD2DA);
    t.setGravity(Gravity.CENTER);
    t.setMaxLines(2);
    LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
    tp.topMargin = dp(3);
    c.addView(t, tp);
    c.setOnClickListener(l);
    return c;
  }

  void showBody(View v) {
    bodyBox.removeAllViews();
    bodyBox.addView(v, new LinearLayout.LayoutParams(-1, -1));
  }

  void onTool(int k) {
    switch (k) {
      case 0: showBody(voiceView()); break;
      case 1: showBody(timerView()); break;
      case 2: toggleDnd(); break;
      case 3: showBody(webView()); break;
      case 4: showApps(); break;
      case 5:
        stopService(new Intent(this, FloatService.class));
        toast("Jendela web ditutup");
        break;
      case 6: {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (Exception e) {}
        collapse();
        break;
      }
      case 7: showBody(infoView()); break;
      case 8: stopSelf(); break;
    }
  }

  void fillStrip() {
    PackageManager pm = getPackageManager();
    String[] fav = {"com.whatsapp", "com.facebook.katana", "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill", "com.instagram.android", "com.google.android.youtube",
        "com.android.vending", "com.roblox.client"};
    int n = 0;
    for (final String pk : fav) {
      if (pm.getLaunchIntentForPackage(pk) == null) continue;
      try {
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(shape(pm.getApplicationIcon(pk), dp(44)));
        iv.setOnClickListener(new View.OnClickListener() {
          public void onClick(View v) { openApp(pk); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
        lp.bottomMargin = dp(10);
        strip.addView(iv, lp);
        n++;
      } catch (Exception e) {}
    }
    View all = iconView(4);
    all.setBackground(circle(false));
    all.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) { showApps(); }
    });
    LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(44), dp(44));
    al.bottomMargin = dp(6);
    strip.addView(all, al);

    // App lainnya, tinggal scroll ke bawah
    Intent q = new Intent(Intent.ACTION_MAIN);
    q.addCategory(Intent.CATEGORY_LAUNCHER);
    Set<String> seen = new HashSet<String>(Arrays.asList(fav));
    seen.add(getPackageName());
    for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
      final String pk = r.activityInfo.packageName;
      if (!seen.add(pk)) continue;
      ImageView iv = new ImageView(this);
      iv.setImageBitmap(shape(r.loadIcon(pm), dp(44)));
      iv.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { openApp(pk); }
      });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
      lp.topMargin = dp(10);
      strip.addView(iv, lp);
    }
  }

  View webView() {
    if (vWeb == null) {
      ScrollView sv = new ScrollView(this);
      GridLayout g = new GridLayout(this);
      g.setColumnCount(3);
      String[][] w = {
        {"Google", "https://www.google.com"}, {"YouTube", "https://m.youtube.com"},
        {"TikTok", "https://www.tiktok.com"}, {"Instagram", "https://www.instagram.com"},
        {"Facebook", "https://m.facebook.com"}, {"X", "https://x.com"}, {"Claude", "https://claude.ai"}
      };
      for (final String[] it : w) {
        TextView c = chip(it[0], false);
        c.setOnClickListener(new View.OnClickListener() {
          public void onClick(View v) { openWeb(it[1]); }
        });
        g.addView(c, chipLp());
      }
      sv.addView(g);
      vWeb = sv;
    }
    return vWeb;
  }

  void openWeb(String url) {
    Intent i = new Intent(this, FloatService.class);
    i.putExtra("url", url);
    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    collapse();
  }

  // ---------- Pengubah suara ----------
  View voiceView() {
    if (vVoice == null) {
      ScrollView sv = new ScrollView(this);
      LinearLayout l = new LinearLayout(this);
      l.setOrientation(LinearLayout.VERTICAL);
      GridLayout g = new GridLayout(this);
      g.setColumnCount(3);
      fxChips = new TextView[FXN.length];
      for (int i = 0; i < FXN.length; i++) {
        final int k = i;
        TextView c = chip(FXN[i], i == fxSel);
        c.setOnClickListener(new View.OnClickListener() {
          public void onClick(View v) { selectFx(k); }
        });
        fxChips[i] = c;
        g.addView(c, chipLp());
      }
      l.addView(g);
      LinearLayout row = new LinearLayout(this);
      row.setGravity(Gravity.CENTER);
      liveBtn = chip("LIVE", false);
      liveBtn.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { toggleLive(); }
      });
      recBtn = chip("REKAM", false);
      recBtn.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { toggleRec(); }
      });
      playBtn = chip("PUTAR", false);
      playBtn.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { playRec(); }
      });
      for (TextView b : new TextView[]{liveBtn, recBtn, playBtn}) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(68), dp(68));
        lp.setMargins(dp(4), dp(8), dp(4), 0);
        row.addView(b, lp);
      }
      l.addView(row);
      TextView hint = tv("Pakai earphone biar nggak berdengung. Efek cuma jalan di sini (live dan rekaman), nggak masuk ke WhatsApp atau game.", 10, 0xFF9AA0AE);
      hint.setPadding(dp(3), dp(6), dp(3), 0);
      l.addView(hint);
      sv.addView(l);
      vVoice = sv;
    }
    return vVoice;
  }

  void selectFx(int k) {
    fxSel = k;
    fxR = FXR[k];
    fxRing = FXRING[k];
    for (int i = 0; i < fxChips.length; i++) paint(fxChips[i], i == k);
  }

  void paint(TextView t, boolean on) {
    t.setBackground(circle(on));
    t.setTextColor(on ? Color.BLACK : Color.WHITE);
  }

  void resetBtns() {
    if (liveBtn == null) return;
    liveBtn.setText("LIVE");
    paint(liveBtn, false);
    recBtn.setText("REKAM");
    paint(recBtn, false);
    playBtn.setText("PUTAR");
    paint(playBtn, false);
  }

  void noMic() {
    toast("Izin mikrofon belum aktif. Buka app SmartBubble, izinkan mikrofon, lalu nyalakan bubble lagi.");
  }

  void toggleLive() {
    if (live) { live = false; return; }
    if (recording || playing) return;
    if (!hasMic()) { noMic(); return; }
    final int sr = 16000;
    int minR = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
    int minT = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
    if (minR <= 0 || minT <= 0) { toast("Perangkat nggak support rekam suara"); return; }
    AudioRecord rec = null;
    AudioTrack trk = null;
    try {
      rec = new AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT, Math.max(minR, 2048) * 2);
      trk = new AudioTrack(AudioManager.STREAM_MUSIC, sr, AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT, Math.max(minT, 1024), AudioTrack.MODE_STREAM);
    } catch (Exception e) {}
    if (rec == null || trk == null || rec.getState() != AudioRecord.STATE_INITIALIZED) {
      toast("Gagal buka mikrofon");
      if (rec != null) rec.release();
      if (trk != null) trk.release();
      return;
    }
    final AudioRecord fr = rec;
    final AudioTrack ft = trk;
    live = true;
    liveBtn.setText("STOP");
    paint(liveBtn, true);
    new Thread(new Runnable() {
      public void run() {
        Fx fx = new Fx();
        short[] b = new short[512];
        try { fr.startRecording(); ft.play(); } catch (Exception e) { live = false; }
        while (live) {
          int n = fr.read(b, 0, b.length);
          if (n < 0) break;
          fx.set(fxR, fxRing);
          for (int i = 0; i < n; i++) b[i] = fx.process(b[i]);
          ft.write(b, 0, n);
        }
        live = false;
        try { fr.stop(); } catch (Exception e) {}
        fr.release();
        try { ft.stop(); } catch (Exception e) {}
        ft.release();
        h.post(new Runnable() { public void run() { resetBtns(); } });
      }
    }).start();
  }

  void toggleRec() {
    if (recording) { recording = false; return; }
    if (live || playing) return;
    if (!hasMic()) { noMic(); return; }
    final int sr = 16000;
    int minR = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
    if (minR <= 0) { toast("Perangkat nggak support rekam suara"); return; }
    AudioRecord rec = null;
    try {
      rec = new AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT, Math.max(minR, 2048) * 2);
    } catch (Exception e) {}
    if (rec == null || rec.getState() != AudioRecord.STATE_INITIALIZED) {
      toast("Gagal buka mikrofon");
      if (rec != null) rec.release();
      return;
    }
    final AudioRecord fr = rec;
    recording = true;
    recBtn.setText("STOP");
    paint(recBtn, true);
    new Thread(new Runnable() {
      public void run() {
        short[] all = new short[sr * 15];
        short[] b = new short[512];
        int len = 0;
        try { fr.startRecording(); } catch (Exception e) { recording = false; }
        while (recording && len < all.length) {
          int n = fr.read(b, 0, Math.min(b.length, all.length - len));
          if (n <= 0) break;
          System.arraycopy(b, 0, all, len, n);
          len += n;
        }
        recording = false;
        try { fr.stop(); } catch (Exception e) {}
        fr.release();
        recData = Arrays.copyOf(all, len);
        h.post(new Runnable() { public void run() { resetBtns(); } });
      }
    }).start();
  }

  void playRec() {
    if (playing) { playing = false; return; }
    if (live || recording) return;
    if (recData == null || recData.length == 0) { toast("Rekam dulu ya"); return; }
    final int sr = 16000;
    int minT = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
    final AudioTrack t = new AudioTrack(AudioManager.STREAM_MUSIC, sr, AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT, Math.max(minT, 1024), AudioTrack.MODE_STREAM);
    final short[] src = recData;
    playing = true;
    playBtn.setText("STOP");
    paint(playBtn, true);
    new Thread(new Runnable() {
      public void run() {
        Fx fx = new Fx();
        short[] b = new short[512];
        try {
          t.play();
          for (int pos = 0; playing && pos < src.length; pos += b.length) {
            int n = Math.min(b.length, src.length - pos);
            fx.set(fxR, fxRing);
            for (int i = 0; i < n; i++) b[i] = fx.process(src[pos + i]);
            t.write(b, 0, n);
          }
          t.stop();
        } catch (Exception e) {}
        t.release();
        playing = false;
        h.post(new Runnable() { public void run() { resetBtns(); } });
      }
    }).start();
  }

  // ---------- Timer ----------
  View timerView() {
    if (vTimer == null) {
      ScrollView sv = new ScrollView(this);
      LinearLayout l = new LinearLayout(this);
      l.setOrientation(LinearLayout.VERTICAL);
      timerTxt = tv("00:00", 30, Color.WHITE);
      timerTxt.setGravity(Gravity.CENTER);
      l.addView(timerTxt, new LinearLayout.LayoutParams(-1, -2));
      GridLayout g = new GridLayout(this);
      g.setColumnCount(3);
      final int[] mins = {1, 3, 5, 10, 30, 0};
      for (final int m : mins) {
        TextView c = chip(m == 0 ? "STOP" : m + " mnt", false);
        c.setOnClickListener(new View.OnClickListener() {
          public void onClick(View v) { startTimer(m); }
        });
        g.addView(c, chipLp());
      }
      l.addView(g);
      sv.addView(l);
      vTimer = sv;
    }
    return vTimer;
  }

  void startTimer(int m) {
    if (cdt != null) cdt.cancel();
    cdt = null;
    if (m == 0) { timerTxt.setText("00:00"); return; }
    cdt = new CountDownTimer(m * 60000L, 500) {
      public void onTick(long ms) {
        long s = (ms + 999) / 1000;
        timerTxt.setText(String.format("%02d:%02d", s / 60, s % 60));
      }
      public void onFinish() {
        timerTxt.setText("00:00");
        toast("Waktu habis!");
        try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(800); } catch (Exception e) {}
      }
    }.start();
  }

  // ---------- Cek HP ----------
  View vInfo;
  TextView cpuTxt, tempTxt, monBtn;
  View graph;
  final float[] hist = new float[40];
  int histN = 0;
  boolean monitoring = true;
  static final int GOLD = 0xFFFFC83D;
  final Runnable infoTick = new Runnable() {
    public void run() {
      if (!monitoring || !expanded || vInfo == null || vInfo.getParent() == null) return;
      updateInfo();
      h.postDelayed(this, 1000);
    }
  };

  View infoView() {
    if (vInfo == null) {
      LinearLayout l = new LinearLayout(this);
      l.setOrientation(LinearLayout.VERTICAL);
      cpuTxt = tv("", 12, Color.WHITE);
      cpuTxt.setTypeface(null, Typeface.BOLD);
      l.addView(cpuTxt);
      graph = new View(this) {
        final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override protected void onDraw(Canvas c) {
          float w = getWidth() - dp(24), ht = getHeight() - dp(12);
          pt.setStrokeWidth(dp(1));
          pt.setTextSize(dp(9));
          for (int k = 0; k <= 2; k++) {
            float y = dp(6) + ht * k / 2f;
            pt.setColor(0x44FFFFFF);
            for (float x = 0; x < w; x += dp(8)) c.drawLine(x, y, x + dp(4), y, pt);
            pt.setColor(0xFFAAAAAA);
            c.drawText(String.valueOf(100 - k * 50), w + dp(4), y + dp(3), pt);
          }
          pt.setColor(GOLD);
          pt.setStrokeWidth(dp(2));
          for (int i = 1; i < histN; i++) {
            c.drawLine(w * (i - 1) / (hist.length - 1), dp(6) + ht * (1 - hist[i - 1] / 100f),
                w * i / (hist.length - 1), dp(6) + ht * (1 - hist[i] / 100f), pt);
          }
        }
      };
      l.addView(graph, new LinearLayout.LayoutParams(-1, 0, 1));
      LinearLayout row = new LinearLayout(this);
      row.setGravity(Gravity.CENTER_VERTICAL);
      tempTxt = tv("", 18, GOLD);
      tempTxt.setTypeface(null, Typeface.BOLD);
      row.addView(tempTxt, new LinearLayout.LayoutParams(0, -2, 1));
      monBtn = tv("Hentikan", 13, GOLD);
      monBtn.setTypeface(null, Typeface.BOLD);
      monBtn.setGravity(Gravity.CENTER);
      GradientDrawable bg = rounded(0x33FFC83D, 16);
      bg.setStroke(dp(1), GOLD);
      monBtn.setBackground(bg);
      monBtn.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) {
          monitoring = !monitoring;
          monBtn.setText(monitoring ? "Hentikan" : "Mulai");
          h.removeCallbacks(infoTick);
          if (monitoring) h.post(infoTick);
        }
      });
      row.addView(monBtn, new LinearLayout.LayoutParams(dp(120), dp(34)));
      l.addView(row);
      vInfo = l;
    }
    updateInfo();
    h.removeCallbacks(infoTick);
    h.postDelayed(infoTick, 1000);
    return vInfo;
  }

  long readNum(String path) {
    try {
      java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(path));
      String line = r.readLine();
      r.close();
      return Long.parseLong(line.trim().split("[^0-9]+")[0]);
    } catch (Exception e) { return -1; }
  }

  void updateInfo() {
    int cores = Runtime.getRuntime().availableProcessors();
    long cur = 0, max = 0;
    for (int i = 0; i < cores; i++) {
      String dir = "/sys/devices/system/cpu/cpu" + i + "/cpufreq/";
      long c = readNum(dir + "scaling_cur_freq");
      long m = readNum(dir + "cpuinfo_max_freq");
      if (c > 0 && m > 0) { cur += c; max += m; }
    }
    int pct = max > 0 ? (int) (cur * 100 / max) : -1;
    if (pct >= 0) {
      if (histN == hist.length) System.arraycopy(hist, 1, hist, 0, --histN);
      hist[histN++] = pct;
    }

    long load = readNum("/sys/class/misc/mali0/device/utilization");
    if (load < 0) load = readNum("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage");

    String temp = "--";
    Intent bat = registerReceiver(null,
        new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    if (bat != null) {
      int t = bat.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, -1);
      if (t > 0) temp = (t / 10f) + " °C";
    }

    cpuTxt.setText("CPU " + (pct >= 0 ? pct + "%" : "--")
        + "     GPU " + (load >= 0 ? load + "%" : "terkunci"));
    tempTxt.setText(temp);
    graph.invalidate();
  }

  // ---------- Jangan ganggu ----------
  void toggleDnd() {
    NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    if (Build.VERSION.SDK_INT < 23) { toast("HP nggak support"); return; }
    if (!nm.isNotificationPolicyAccessGranted()) {
      toast("Izinkan SmartBubble dulu");
      Intent i = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
      i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      try { startActivity(i); } catch (Exception e) {}
      collapse();
      return;
    }
    boolean on = nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
    nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_ALL
        : NotificationManager.INTERRUPTION_FILTER_PRIORITY);
    toast(on ? "Jangan ganggu mati" : "Jangan ganggu nyala");
  }

  // ---------- Daftar app ----------
  String webUrl(String pk) {
    String[][] m = {
      {"com.google.android.youtube", "https://m.youtube.com"},
      {"com.zhiliaoapp.musically", "https://www.tiktok.com"},
      {"com.ss.android.ugc.trill", "https://www.tiktok.com"},
      {"com.instagram.android", "https://www.instagram.com"},
      {"com.facebook.katana", "https://m.facebook.com"},
      {"com.whatsapp", "https://web.whatsapp.com"},
      {"com.twitter.android", "https://x.com"},
      {"com.android.chrome", "https://www.google.com"},
      {"com.google.android.googlequicksearchbox", "https://www.google.com"},
      {"com.google.android.gm", "https://mail.google.com"},
      {"com.google.android.apps.maps", "https://maps.google.com"},
      {"org.telegram.messenger", "https://web.telegram.org"},
      {"com.spotify.music", "https://open.spotify.com"},
      {"com.shopee.id", "https://shopee.co.id"},
      {"com.tokopedia.tkpd", "https://www.tokopedia.com"},
      {"com.anthropic.claude", "https://claude.ai"}
    };
    for (String[] e : m) if (e[0].equals(pk)) return e[1];
    return null;
  }

  void showApps() {
    if (vApps == null) {
      ScrollView sv = new ScrollView(this);
      GridLayout g = new GridLayout(this);
      g.setColumnCount(4);
      PackageManager pm = getPackageManager();
      Intent q = new Intent(Intent.ACTION_MAIN);
      q.addCategory(Intent.CATEGORY_LAUNCHER);
      Set<String> seen = new HashSet<String>();
      for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
        final String pk = r.activityInfo.packageName;
        if (!seen.add(pk)) continue;
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(shape(r.loadIcon(pm), dp(48)));
        iv.setOnClickListener(new View.OnClickListener() {
          public void onClick(View v) { openApp(pk); }
        });
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = dp(48);
        lp.height = dp(48);
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        g.addView(iv, lp);
      }
      sv.addView(g);
      vApps = sv;
    }
    showBody(vApps);
  }

  // Buka app ASLI di jendela bawaan HP (freeform)
  void openApp(String pk) {
    Intent i = getPackageManager().getLaunchIntentForPackage(pk);
    if (i == null) { toast("App nggak bisa dibuka"); return; }
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    // Claude yang masih jalan layar penuh harus dimulai ulang biar jadi freeform
    if (pk.equals("com.anthropic.claude")) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
    try {
      Bundle b = null;
      if (Build.VERSION.SDK_INT >= 24) {
        ActivityOptions o = ActivityOptions.makeBasic();
        try {
          ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class).invoke(o, 5); // 5 = freeform
        } catch (Exception e) {}
        o.setLaunchBounds(new Rect(dp(30), dp(100), dp(310), dp(600)));
        b = o.toBundle();
      }
      startActivity(i, b);
    } catch (Exception e) { toast("Gagal buka app"); }
    collapse();
  }

  Bitmap shape(Drawable d, int size) {
    Bitmap src = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(src);
    int pad = (Build.VERSION.SDK_INT >= 26 && d instanceof AdaptiveIconDrawable) ? size / 4 : 0;
    d.setBounds(-pad, -pad, size + pad, size + pad);
    d.draw(c);
    Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
    Canvas oc = new Canvas(out);
    Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    oc.drawOval(new RectF(0, 0, size, size), pt);
    pt.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
    oc.drawBitmap(src, 0, 0, pt);
    return out;
  }

  @Override public void onDestroy() {
    live = false;
    recording = false;
    playing = false;
    h.removeCallbacks(infoTick);
    if (cdt != null) cdt.cancel();
    if (host != null) {
      try { wm.removeView(host); } catch (Exception e) {}
      host = null;
    }
    super.onDestroy();
  }
}
