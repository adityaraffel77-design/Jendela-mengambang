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
  static final String[] FXN = {"Normal", "Anak", "Tinggi", "Berat", "Monster", "Robot"};
  static final float[] FXR = {1f, 1.7f, 1.3f, 0.78f, 0.62f, 1f};
  static final boolean[] FXRING = {false, false, false, false, false, true};

  static class Fx {
    static final float W = 1024f;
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

  TextView chip(String s, boolean on) {
    TextView t = tv(s, 12, Color.WHITE);
    t.setGravity(Gravity.CENTER);
    t.setBackground(rounded(on ? 0xFF0A84FF : 0x26FFFFFF, 14));
    return t;
  }

  GridLayout.LayoutParams chipLp() {
    GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
    lp.width = dp(70);
    lp.height = dp(34);
    lp.setMargins(dp(3), dp(3), dp(3), dp(3));
    return lp;
  }

  TextView btn(String s, int color) {
    TextView t = tv(s, 13, Color.WHITE);
    t.setTypeface(null, Typeface.BOLD);
    t.setGravity(Gravity.CENTER);
    t.setBackground(rounded(color, 12));
    return t;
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
    strip.setBackground(rounded(0xE6121316, 22));
    LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(62), -2);
    sl.setMargins(dp(6), 0, 0, 0);
    exp.addView(strip, sl);
    panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setPadding(dp(12), dp(12), dp(12), dp(12));
    panel.setBackground(rounded(0xEB17191E, 22));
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
    int need = dp(450);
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
    TextView title = tv("SMARTBUBBLE", 17, 0xFF2D9CFF);
    title.setTypeface(null, Typeface.BOLD);
    title.setLetterSpacing(0.08f);
    panel.addView(title);

    GridLayout g = new GridLayout(this);
    g.setColumnCount(4);
    String[][] tl = {
      {"🎤", "Pengubah suara"}, {"⏰", "Timer"}, {"🌙", "Jangan ganggu"}, {"🌐", "Jendela web"},
      {"📱", "Semua app"}, {"🚫", "Tutup web"}, {"🏠", "Buka app"}, {"❌", "Tutup"}
    };
    for (int i = 0; i < tl.length; i++) {
      final int k = i;
      View c = tool(tl[i][0], tl[i][1], new View.OnClickListener() {
        public void onClick(View v) { onTool(k); }
      });
      GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
      lp.width = dp(62);
      lp.height = dp(76);
      g.addView(c, lp);
    }
    LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, -2);
    gl.topMargin = dp(8);
    panel.addView(g, gl);

    bodyBox = new LinearLayout(this);
    bodyBox.setPadding(dp(8), dp(8), dp(8), dp(8));
    bodyBox.setBackground(rounded(0x1AFFFFFF, 14));
    LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(206));
    bl.topMargin = dp(6);
    panel.addView(bodyBox, bl);
    showBody(webView());
  }

  View tool(String ic, String label, View.OnClickListener l) {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setGravity(Gravity.CENTER_HORIZONTAL);
    TextView i = tv(ic, 20, Color.WHITE);
    i.setGravity(Gravity.CENTER);
    i.setBackground(oval(0x2EFFFFFF));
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
      case 7: stopSelf(); break;
    }
  }

  void fillStrip() {
    PackageManager pm = getPackageManager();
    String[] fav = {"com.whatsapp", "com.facebook.katana", "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill", "com.instagram.android", "com.google.android.youtube",
        "com.android.vending", "com.roblox.client"};
    int n = 0;
    for (final String pk : fav) {
      if (n >= 6) break;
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
    TextView all = tv("▦", 22, Color.WHITE);
    all.setGravity(Gravity.CENTER);
    all.setBackground(oval(0x2EFFFFFF));
    all.setOnClickListener(new View.OnClickListener() {
      public void onClick(View v) { showApps(); }
    });
    LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(44), dp(44));
    al.bottomMargin = dp(6);
    strip.addView(all, al);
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
      liveBtn = btn("🎧  Mulai LIVE", 0xFF0A84FF);
      liveBtn.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { toggleLive(); }
      });
      LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(-1, dp(38));
      a.setMargins(dp(3), dp(6), dp(3), 0);
      l.addView(liveBtn, a);
      LinearLayout row = new LinearLayout(this);
      recBtn = btn("⏺ Rekam", 0x33FFFFFF);
      recBtn.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { toggleRec(); }
      });
      playBtn = btn("▶ Putar", 0x33FFFFFF);
      playBtn.setOnClickListener(new View.OnClickListener() {
        public void onClick(View v) { playRec(); }
      });
      LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, dp(36), 1);
      b1.setMargins(dp(3), 0, dp(3), 0);
      LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, dp(36), 1);
      b2.setMargins(dp(3), 0, dp(3), 0);
      row.addView(recBtn, b1);
      row.addView(playBtn, b2);
      LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
      rl.topMargin = dp(6);
      l.addView(row, rl);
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
    for (int i = 0; i < fxChips.length; i++)
      fxChips[i].setBackground(rounded(i == k ? 0xFF0A84FF : 0x26FFFFFF, 14));
  }

  void resetBtns() {
    if (liveBtn == null) return;
    liveBtn.setText("🎧  Mulai LIVE");
    liveBtn.setBackground(rounded(0xFF0A84FF, 12));
    recBtn.setText("⏺ Rekam");
    recBtn.setBackground(rounded(0x33FFFFFF, 12));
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
          AudioFormat.ENCODING_PCM_16BIT, Math.max(minT, 2048) * 2, AudioTrack.MODE_STREAM);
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
    liveBtn.setText("⏹  Stop LIVE");
    liveBtn.setBackground(rounded(0xFFE5484D, 12));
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
      rec = new AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioForm
