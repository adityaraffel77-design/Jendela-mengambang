package com.reyz.floatwin;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;

public class MainActivity extends Activity {
  WebView w;
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    if (Build.VERSION.SDK_INT >= 33)
      requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    w = new WebView(this);
    setContentView(w);
    w.getSettings().setJavaScriptEnabled(true);
    w.addJavascriptInterface(new Bridge(), "Android");
    w.loadUrl("file:///android_asset/index.html");
  }
  @Override protected void onResume() {
    super.onResume();
    if (w != null) w.evaluateJavascript("window.onResumeApp&&onResumeApp()", null);
  }
  class Bridge {
    @JavascriptInterface public boolean hasPerm() {
      return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(MainActivity.this);
    }
    @JavascriptInterface public void askPerm() {
      startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
          Uri.parse("package:" + getPackageName())));
    }
    @JavascriptInterface public void startFloat(String url) {
      Intent i = new Intent(MainActivity.this, FloatService.class);
      i.putExtra("url", url);
      if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    }
    @JavascriptInterface public void stopFloat() {
      stopService(new Intent(MainActivity.this, FloatService.class));
    }
    @JavascriptInterface public void startBubble() {
      Intent i = new Intent(MainActivity.this, BubbleService.class);
      if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    }
    @JavascriptInterface public void stopBubble() {
      stopService(new Intent(MainActivity.this, BubbleService.class));
    }
  }
}
