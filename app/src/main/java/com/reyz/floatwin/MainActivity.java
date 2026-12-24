package com.reyz.floatwin;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;

public class MainActivity extends Activity {
  WebView w;
  boolean pendingBubble = false;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    if (Build.VERSION.SDK_INT >= 33)
      requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    w = new WebView(this);
    setContentView(w);
    w.getSettings().setJavaScriptEnabled(true);
    w.getSettings().setMediaPlaybackRequiresUserGesture(false); // video boleh langsung bersuara
    w.addJavascriptInterface(new Bridge(), "Android");
    w.loadUrl("file:///android_asset/index.html");
    new AlertDialog.Builder(this) // pop-up pas loading screen
        .setTitle("SmartBubble")
        .setMessage("created by Reyz")
        .setPositiveButton("OKE", null)
        .show();
  }

  @Override protected void onResume() {
    super.onResume();
    if (w != null) w.evaluateJavascript("window.onResumeApp&&onResumeApp()", null);
  }

  @Override protected void onPause() {
    super.onPause();
    // suara video berhenti pas app ditinggal
    if (w != null) w.evaluateJavascript("document.getElementById('v').pause()", null);
  }

  void doStartBubble() {
    Intent i = new Intent(this, BubbleService.class);
    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
  }

  @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
    super.onRequestPermissionsResult(code, perms, res);
    if (code == 2 && pendingBubble) {
      pendingBubble = false;
      doStartBubble();
    }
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
      runOnUiThread(new Runnable() {
        public void run() {
          if (Build.VERSION.SDK_INT >= 23
              && checkSelfPermission("android.permission.RECORD_AUDIO") != PackageManager.PERMISSION_GRANTED) {
            pendingBubble = true;
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 2);
          } else doStartBubble();
        }
      });
    }
    @JavascriptInterface public void stopBubble() {
      stopService(new Intent(MainActivity.this, BubbleService.class));
    }
  }
}
