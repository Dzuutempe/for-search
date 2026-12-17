package com.khadama.forsearch;
import android.app.Activity; import android.content.*; import android.graphics.drawable.ColorDrawable;
import android.os.Bundle; import android.provider.Settings; import android.webkit.*;

public class MainActivity extends Activity {
    SharedPreferences p;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("s", 0);
        getWindow().setBackgroundDrawable(new ColorDrawable(0xFF0F1012));
        getWindow().setStatusBarColor(0xFF0F1012); getWindow().setNavigationBarColor(0xFF0F1012);
        WebView w = new WebView(this);
        w.setBackgroundColor(0xFF0F1012);
        w.getSettings().setJavaScriptEnabled(true);
        w.addJavascriptInterface(this, "A");
        w.loadUrl("file:///android_asset/ui.html");
        setContentView(w);
    }
    @JavascriptInterface public void access() { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
    @JavascriptInterface public boolean flag(String k) { return p.getBoolean(k, false); }
    @JavascriptInterface public void setFlag(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    @JavascriptInterface public int num(String k, int d) { return p.getInt(k, d); }
    @JavascriptInterface public void setNum(String k, int v) { p.edit().putInt(k, v).apply(); }
}
