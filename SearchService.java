package com.khadama.forsearch;
import android.accessibilityservice.AccessibilityService; import android.app.Dialog; import android.content.*;
import android.content.res.Configuration; import android.graphics.*; import android.graphics.drawable.*;
import android.net.Uri; import android.os.*; import android.provider.MediaStore; import android.view.*;
import android.view.accessibility.AccessibilityEvent; import android.webkit.*; import android.widget.*;
import com.google.mlkit.vision.common.InputImage; import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions; import java.io.OutputStream;

public class SearchService extends AccessibilityService {
    static final int GREY = 0x99555555;
    Dialog bubble, menu, select, bar, web; WebView page; SharedPreferences p; long last;
    final Handler h = new Handler(Looper.getMainLooper());
    final SharedPreferences.OnSharedPreferenceChangeListener watch = (s, k) -> showBubble();

    @Override protected void onServiceConnected() {
        p = getSharedPreferences("s", 0); p.registerOnSharedPreferenceChangeListener(watch); showBubble();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() {}
    @Override public boolean onUnbind(Intent i) {
        p.unregisterOnSharedPreferenceChangeListener(watch);
        close(bubble); close(menu); closeSelect(); closeWeb(); return false;
    }
    @Override protected boolean onKeyEvent(KeyEvent e) {
        int key = p.getBoolean("up", false) ? KeyEvent.KEYCODE_VOLUME_UP : KeyEvent.KEYCODE_VOLUME_DOWN;
        if (!p.getBoolean("volume", false) || e.getKeyCode() != key || e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0) return false;
        if (e.getEventTime() - last < 400) { last = 0; showMenu(); return true; }
        last = e.getEventTime(); return false;
    }
    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }
    int sw() { return getSystemService(WindowManager.class).getCurrentWindowMetrics().getBounds().width(); }
    int sh() { return getSystemService(WindowManager.class).getCurrentWindowMetrics().getBounds().height(); }
    void close(Dialog d) { if (d != null) d.dismiss(); }
    void closeSelect() { close(select); close(bar); }
    void closeWeb() { close(web); if (page != null) { page.destroy(); page = null; } web = null; }

    // jendela overlay dengan latar buram asli
    Dialog overlay(View v, int w, int ht, int x, int y, int gravity, float radius, int color) {
        Dialog d = new Dialog(new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Light_NoActionBar));
        d.requestWindowFeature(Window.FEATURE_NO_TITLE); d.setContentView(v);
        Window win = d.getWindow();
        win.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radius));
        win.setBackgroundDrawable(g);
        if (color != 0) win.setBackgroundBlurRadius(dp(24));
        win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        win.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        WindowManager.LayoutParams l = win.getAttributes();
        l.width = w; l.height = ht; l.x = x; l.y = y; l.gravity = gravity; l.windowAnimations = 0;
        l.setFitInsetsTypes(0);
        l.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        win.setAttributes(l); win.getDecorView().setPadding(0, 0, 0, 0);
        d.show(); win.setLayout(w, ht); return d;
    }
    TextView button(String t, int size, View.OnClickListener c) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(size); v.setTextColor(Color.WHITE);
        v.setGravity(Gravity.CENTER); v.setOnClickListener(c); return v;
    }
    interface Drag { void move(int dx, int dy); }
    void drag(View v, Drag d) {
        float[] s = new float[4];
        v.setOnTouchListener((x, e) -> {
            if (e.getAction() == 0) { s[0] = s[2] = e.getRawX(); s[1] = s[3] = e.getRawY(); }
            if (e.getAction() == 2) { d.move((int) (e.getRawX() - s[2]), (int) (e.getRawY() - s[3])); s[2] = e.getRawX(); s[3] = e.getRawY(); }
            if (e.getAction() == 1 && Math.hypot(e.getRawX() - s[0], e.getRawY() - s[1]) < dp(8)) x.performClick();
            return true;
        });
    }
    void showBubble() {
        close(bubble); bubble = null;
        if (p.getBoolean("hide", false) || p.getBoolean("volume", false)) return;
        int n = dp(p.getInt("bubble", 56));
        TextView v = button("D", 20, x -> showMenu());
        bubble = overlay(v, n, n, 0, sh() / 3, Gravity.TOP | Gravity.LEFT, 60, GREY);
        drag(v, (dx, dy) -> {
            WindowManager.LayoutParams l = bubble.getWindow().getAttributes(); l.x += dx; l.y += dy;
            bubble.getWindow().setAttributes(l);
        });
    }
    void showMenu() {
        close(menu); closeSelect();
        int w = dp(p.getInt("menu", 80));
        LinearLayout box = new LinearLayout(this); box.setOrientation(1);
        box.addView(button("✕", 22, v -> close(menu)), w, w);
        TextView s = button("⌕", 40, v -> { close(menu); showSelect(); });
        GradientDrawable c = new GradientDrawable(); c.setShape(1); c.setColor(0x66FFFFFF); s.setBackground(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w * 9 / 10, w * 9 / 10);
        lp.setMargins(w / 20, 0, w / 20, w / 20); box.addView(s, lp);
        menu = overlay(box, w, w * 2, dp(8), 0, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 100, GREY);
    }
    void showSelect() {
        if (bubble != null) bubble.hide();
        float f = p.getInt("circle", 70) / 100f;
        RectF r = new RectF(sw() * (1 - f) / 2, sh() * (1 - f) / 2, sw() * (1 + f) / 2, sh() * (1 + f) / 2);
        View v = new View(this) {
            final Paint q = new Paint(1); int mode; float px, py;
            @Override protected void onDraw(Canvas c) {
                q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(dp(5)); q.setColor(0xAA666666);
                c.drawRoundRect(r, dp(14), dp(14), q);
            }
            @Override public boolean onTouchEvent(MotionEvent e) {
                float x = e.getX(), y = e.getY();
                if (e.getAction() == 0) {
                    boolean L = Math.abs(x - r.left) < dp(36), R = Math.abs(x - r.right) < dp(36);
                    boolean T = Math.abs(y - r.top) < dp(36), B = Math.abs(y - r.bottom) < dp(36);
                    mode = (L || R) && (T || B) ? (L ? 1 : 2) | (T ? 4 : 8) : r.contains(x, y) ? 16 : 0;
                } else if (e.getAction() == 2) {
                    int min = dp(60);
                    if (mode == 16) r.offset(x - px, y - py);
                    if ((mode & 1) != 0) r.left = Math.max(0, Math.min(x, r.right - min));
                    if ((mode & 2) != 0) r.right = Math.min(getWidth(), Math.max(x, r.left + min));
                    if ((mode & 4) != 0) r.top = Math.max(0, Math.min(y, r.bottom - min));
                    if ((mode & 8) != 0) r.bottom = Math.min(getHeight(), Math.max(y, r.top + min));
                    invalidate();
                }
                px = x; py = y; return true;
            }
        };
        select = overlay(v, sw(), sh(), 0, 0, Gravity.TOP | Gravity.LEFT, 0, 0);
        LinearLayout b = new LinearLayout(this);
        b.addView(button("✕", 24, x -> { closeSelect(); if (bubble != null) bubble.show(); }), dp(70), dp(60));
        b.addView(button("✓", 28, x -> {
            int[] o = new int[2]; v.getLocationOnScreen(o);
            Rect cut = new Rect((int) r.left + o[0], (int) r.top + o[1], (int) r.right + o[0], (int) r.bottom + o[1]);
            closeSelect(); h.postDelayed(() -> capture(cut), 350);
        }), dp(70), dp(60));
        bar = overlay(b, dp(140), dp(60), 0, dp(70), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 40, GREY);
    }
    void toast(String s) { Toast.makeText(this, s, 1).show(); }
    void capture(Rect cut) {
        takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
            public void onSuccess(ScreenshotResult s) {
                if (bubble != null) bubble.show();
                Bitmap full = Bitmap.wrapHardwareBuffer(s.getHardwareBuffer(), s.getColorSpace()).copy(Bitmap.Config.ARGB_8888, false);
                s.getHardwareBuffer().close();
                if (!cut.intersect(0, 0, full.getWidth(), full.getHeight())) return;
                Bitmap part = Bitmap.createBitmap(full, cut.left, cut.top, cut.width(), cut.height());
                if (p.getBoolean("photo", false)) { lens(part); return; }
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromBitmap(part, 0))
                    .addOnSuccessListener(t -> { if (t.getText().trim().isEmpty()) toast("Tidak ada teks di kotak. Ganti ke mode foto."); else showWeb(t.getText().trim()); })
                    .addOnFailureListener(e -> toast("Gagal membaca teks, coba lagi"));
            }
            public void onFailure(int code) { if (bubble != null) bubble.show(); toast("Gagal ambil layar, coba lagi"); }
        });
    }
    void lens(Bitmap b) {
        try {
            ContentValues c = new ContentValues();
            c.put("_display_name", "forsearch_" + System.currentTimeMillis() + ".png"); c.put("mime_type", "image/png");
            Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c);
            try (OutputStream o = getContentResolver().openOutputStream(u)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u)
                .setPackage("com.google.android.googlequicksearchbox")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Exception e) { toast("Google Lens tidak bisa dibuka"); }
    }
    void showWeb(String q) {
        closeWeb();
        int w = sw() * p.getInt("window", 75) / 100, ht = sh() * p.getInt("window", 75) / 100;
        Configuration cf = new Configuration(getResources().getConfiguration()); cf.densityDpi = p.getInt("dpi", 320);
        page = new WebView(createConfigurationContext(cf));
        page.getSettings().setJavaScriptEnabled(true); page.getSettings().setDomStorageEnabled(true);
        page.setWebViewClient(new WebViewClient());
        page.loadUrl("https://www.google.com/search?udm=50&q=" + Uri.encode(q));
        FrameLayout f = new FrameLayout(this);
        FrameLayout.LayoutParams body = new FrameLayout.LayoutParams(-1, -1); body.setMargins(dp(6), dp(40), dp(6), dp(30));
        f.addView(page, body);
        TextView top = button("━━", 14, null); f.addView(top, new FrameLayout.LayoutParams(-1, dp(40)));
        f.addView(button("✕", 20, v -> closeWeb()), new FrameLayout.LayoutParams(dp(44), dp(40)));
        TextView left = button("◣", 16, null), right = button("◢", 16, null);
        f.addView(left, new FrameLayout.LayoutParams(dp(40), dp(30), Gravity.BOTTOM | Gravity.LEFT));
        f.addView(right, new FrameLayout.LayoutParams(dp(40), dp(30), Gravity.BOTTOM | Gravity.RIGHT));
        web = overlay(f, w, ht, (sw() - w) / 2, (sh() - ht) / 2, Gravity.TOP | Gravity.LEFT, 24, GREY);
        web.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        drag(top, (dx, dy) -> resize(dx, dy, 0, 0));
        drag(left, (dx, dy) -> resize(dx, 0, -dx, dy));
        drag(right, (dx, dy) -> resize(0, 0, dx, dy));
    }
    void resize(int dx, int dy, int dw, int dh) {
        Window win = web.getWindow(); WindowManager.LayoutParams l = win.getAttributes();
        if (l.width + dw < dp(200)) { dx = 0; dw = 0; }
        if (l.height + dh < dp(200)) dh = 0;
        l.x += dx; l.y += dy; l.width += dw; l.height += dh; win.setAttributes(l);
    }
}
