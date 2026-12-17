package com.khadama.forsearch;
import android.accessibilityservice.AccessibilityService; import android.app.Dialog; import android.content.*;
import android.content.res.Configuration; import android.graphics.*; import android.graphics.drawable.*;
import android.net.Uri; import android.os.*; import android.provider.MediaStore; import android.view.*;
import android.view.accessibility.AccessibilityEvent; import android.webkit.*; import android.widget.*;
import com.google.mlkit.vision.common.InputImage; import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions; import java.io.OutputStream;

public class SearchService extends AccessibilityService {
    static final int GREY = 0x5C000000;
    Dialog bubble, menu, select, bar, web; WebView page; Bitmap frost; SharedPreferences p; long last;
    final Handler h = new Handler(Looper.getMainLooper());
    final SharedPreferences.OnSharedPreferenceChangeListener watch = (s, k) -> showBubble();

    @Override protected void onServiceConnected() {
        p = getSharedPreferences("s", 0); p.registerOnSharedPreferenceChangeListener(watch); snap(this::showBubble);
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
        win.setBackgroundDrawable(color == 0 ? g : frosted(win, dp(radius), color));
        win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        win.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        WindowManager.LayoutParams l = win.getAttributes();
        l.width = w; l.height = ht; l.x = x; l.y = y; l.gravity = gravity; l.windowAnimations = 0;
        l.setFitInsetsTypes(0);
        l.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        win.setAttributes(l); win.getDecorView().setPadding(0, 0, 0, 0);
        d.show(); win.setLayout(w, ht); return d;
    }
    Drawable frosted(Window win, float radius, int tint) {
        return new Drawable() {
            final Paint q = new Paint(Paint.FILTER_BITMAP_FLAG);
            @Override public void draw(Canvas c) {
                int[] o = new int[2]; win.getDecorView().getLocationOnScreen(o);
                Path path = new Path(); path.addRoundRect(new RectF(getBounds()), radius, radius, Path.Direction.CW);
                c.save(); c.clipPath(path);
                if (frost != null) c.drawBitmap(frost, null, new Rect(-o[0], -o[1], sw() - o[0], sh() - o[1]), q);
                else c.drawColor(0xFFCCCCCC);
                c.drawColor(tint); c.restore();
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }
    static Bitmap blur(Bitmap full) {
        Bitmap b = Bitmap.createScaledBitmap(full, full.getWidth() / 8, full.getHeight() / 8, true).copy(Bitmap.Config.ARGB_8888, true);
        int w = b.getWidth(), ht = b.getHeight(), r = 3;
        int[] a = new int[w * ht], out = new int[w * ht]; b.getPixels(a, 0, w, 0, 0, w, ht);
        for (int pass = 0; pass < 4; pass++) {
            boolean flat = pass % 2 == 0;
            for (int y = 0; y < ht; y++) for (int x = 0; x < w; x++) {
                int red = 0, green = 0, blue = 0;
                for (int k = -r; k <= r; k++) {
                    int c = a[flat ? y * w + Math.max(0, Math.min(w - 1, x + k)) : Math.max(0, Math.min(ht - 1, y + k)) * w + x];
                    red += Color.red(c); green += Color.green(c); blue += Color.blue(c);
                }
                out[y * w + x] = Color.rgb(red / 7, green / 7, blue / 7);
            }
            System.arraycopy(out, 0, a, 0, a.length);
        }
        b.setPixels(a, 0, w, 0, 0, w, ht); return b;
    }
    void snap(Runnable then) {
        takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
            public void onSuccess(ScreenshotResult s) {
                Bitmap hw = Bitmap.wrapHardwareBuffer(s.getHardwareBuffer(), s.getColorSpace());
                frost = blur(hw.copy(Bitmap.Config.ARGB_8888, false)); s.getHardwareBuffer().close(); then.run();
            }
            public void onFailure(int code) { then.run(); }
        });
    }
    // 0 bubble, 1 menu, 2 batal/centang, 3 silang jendela
    View icon(int type, java.util.function.BiConsumer<Float, Float> tap) {
        View v = new View(this) {
            final Paint q = new Paint(1); float tx, ty;
            void line(Canvas c, float u, float x1, float y1, float x2, float y2) { c.drawLine(x1 * u, y1 * u, x2 * u, y2 * u, q); }
            void cross(Canvas c, float u, float x, float y, float r) { line(c, u, x - r, y - r, x + r, y + r); line(c, u, x - r, y + r, x + r, y - r); }
            void lens(Canvas c, float u, float x, float y, float k) {
                c.drawCircle(x * u, y * u, .147f * k * u, q);
                line(c, u, x + .105f * k, y + .105f * k, x + .206f * k, y + .206f * k);
            }
            @Override protected void onDraw(Canvas c) {
                float u = type == 2 ? getHeight() : getWidth();
                q.setColor(Color.WHITE); q.setStyle(Paint.Style.STROKE); q.setStrokeCap(Paint.Cap.ROUND);
                q.setStrokeWidth(u * (type == 1 ? .018f : type == 2 ? .045f : .04f));
                if (type == 0) lens(c, u, .47f, .47f, 1.3f);
                if (type == 1) {
                    q.setStyle(Paint.Style.FILL); q.setColor(0x66FFFFFF); c.drawCircle(.5f * u, 1.096f * u, .449f * u, q);
                    q.setStyle(Paint.Style.STROKE); q.setColor(Color.WHITE);
                    lens(c, u, .467f, 1.063f, 1);
                    q.setStrokeWidth(u * .026f); cross(c, u, .5f, .37f, .08f);
                }
                if (type == 2) {
                    q.setStrokeWidth(u * .045f);
                    cross(c, u, .6f, .49f, .12f);
                    line(c, u, 1.07f, .5f, 1.15f, .59f); line(c, u, 1.15f, .59f, 1.33f, .38f);
                }
                if (type == 3) {
                    // buram asli: isi halaman di belakang tombol diperkecil lalu dibesarkan lagi
                    int n = Math.max(1, (int) u / 7);
                    Bitmap small = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
                    Canvas sc = new Canvas(small); sc.drawColor(Color.WHITE);
                    if (page != null) {
                        sc.scale(n / u, n / u); sc.translate(-dp(7) - page.getScrollX(), -dp(7) - page.getScrollY()); page.draw(sc);
                    }
                    Path round = new Path(); round.addCircle(u / 2, u / 2, u / 2, Path.Direction.CW);
                    c.save(); c.clipPath(round);
                    q.setFilterBitmap(true); c.drawBitmap(small, null, new RectF(0, 0, u, u), q);
                    c.drawColor(0x8C45484D); c.restore();
                    postInvalidateDelayed(200);
                    q.setStyle(Paint.Style.STROKE); q.setColor(Color.WHITE); q.setStrokeWidth(u * .055f); cross(c, u, .5f, .5f, .14f);
                }
            }
            @Override public boolean onTouchEvent(MotionEvent e) { tx = e.getX(); ty = e.getY(); return super.onTouchEvent(e); }
            @Override public boolean performClick() { tap.accept(tx, ty); return super.performClick(); }
        };
        v.setClickable(true); return v;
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
        View v = icon(0, (x, y) -> showMenu());
        bubble = overlay(v, n, n, 0, sh() / 3, Gravity.TOP | Gravity.LEFT, 60, GREY);
        drag(v, (dx, dy) -> {
            WindowManager.LayoutParams l = bubble.getWindow().getAttributes(); l.x += dx; l.y += dy;
            bubble.getWindow().setAttributes(l);
            bubble.getWindow().getDecorView().postInvalidateDelayed(16);
        });
    }
    void showMenu() {
        close(menu); closeSelect();
        snap(this::buildMenu);
    }
    void buildMenu() {
        close(menu);
        if (bubble != null) bubble.getWindow().getDecorView().invalidate();
        int w = dp(p.getInt("menu", 80));
        View m = icon(1, (x, y) -> { close(menu); if (y > w * .62f) showSelect(); });
        menu = overlay(m, w, (int) (w * 1.6f), dp(8), 0, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 100, GREY);
    }
    void showSelect() {
        if (bubble != null) bubble.hide();
        // ukuran dan posisi awal diukur dari screenshot contoh
        float bw = sw() * p.getInt("circle3", 94) / 100f, left = (sw() - bw) / 2, top = sh() * .056f;
        RectF r = new RectF(left, top, left + bw, top + Math.min(bw * 1.07f, sh() * .85f));
        View v = new View(this) {
            final Paint q = new Paint(1); int mode; float px, py;
            @Override protected void onDraw(Canvas c) {
                q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(dp(2.5f));
                if (frost != null) { // garis buram: diisi versi buram layar di belakangnya
                    int[] o = new int[2]; getLocationOnScreen(o);
                    Matrix m = new Matrix(); m.setScale((float) sw() / frost.getWidth(), (float) sh() / frost.getHeight()); m.postTranslate(-o[0], -o[1]);
                    BitmapShader bs = new BitmapShader(frost, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); bs.setLocalMatrix(m);
                    q.setColor(Color.BLACK); q.setShader(bs); c.drawRoundRect(r, dp(10), dp(10), q); q.setShader(null);
                }
                q.setColor(0x66FFFFFF); c.drawRoundRect(r, dp(10), dp(10), q);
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
                    invalidate(); placeBar(this, r);
                }
                px = x; py = y; return true;
            }
        };
        select = overlay(v, sw(), sh(), 0, 0, Gravity.TOP | Gravity.LEFT, 0, 0);
        View b = icon(2, (x, y) -> {
            if (x < dp(32.5f)) { closeSelect(); if (bubble != null) bubble.show(); return; }
            int[] o = new int[2]; v.getLocationOnScreen(o);
            Rect cut = new Rect((int) r.left + o[0], (int) r.top + o[1], (int) r.right + o[0], (int) r.bottom + o[1]);
            closeSelect(); h.postDelayed(() -> capture(cut), 350);
        });
        bar = overlay(b, dp(65), dp(36), 0, 0, Gravity.TOP | Gravity.LEFT, 18, 0x99404040);
        v.post(() -> placeBar(v, r));
    }
    void placeBar(View v, RectF r) {
        if (bar == null || !bar.isShowing()) return;
        int[] o = new int[2]; v.getLocationOnScreen(o);
        WindowManager.LayoutParams l = bar.getWindow().getAttributes();
        l.x = o[0] + (int) r.centerX() - dp(32.5f); l.y = o[1] + (int) r.bottom - dp(42);
        bar.getWindow().setAttributes(l); bar.getWindow().getDecorView().postInvalidateDelayed(16);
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
        int w = sw() * p.getInt("window2", 77) / 100, ht = (int) Math.min(w * 1.637f, sh() * .75f);
        Configuration cf = new Configuration(getResources().getConfiguration()); cf.densityDpi = p.getInt("dpi2", 320);
        cf.uiMode = (cf.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
        page = new WebView(new ContextThemeWrapper(createConfigurationContext(cf), android.R.style.Theme_DeviceDefault_Light_NoActionBar));
        page.setBackgroundColor(Color.WHITE);
        page.getSettings().setJavaScriptEnabled(true); page.getSettings().setDomStorageEnabled(true);
        page.setWebViewClient(new WebViewClient());
        page.loadUrl("https://www.google.com/search?udm=50&q=" + Uri.encode(q));
        FrameLayout f = new FrameLayout(this);
        f.addView(page, new FrameLayout.LayoutParams(-1, -1));
        // area geser dan sudut resize dibuat tak terlihat supaya bersih seperti foto
        View top = new View(this), left = new View(this), right = new View(this);
        f.addView(top, new FrameLayout.LayoutParams(-1, dp(28)));
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(dp(33), dp(33)); cl.setMargins(dp(7), dp(7), 0, 0);
        f.addView(icon(3, (x, y) -> closeWeb()), cl);
        f.addView(left, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.BOTTOM | Gravity.LEFT));
        f.addView(right, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.BOTTOM | Gravity.RIGHT));
        f.setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(12)); }
        });
        f.setClipToOutline(true);
        web = overlay(f, w, ht, (sw() - w) / 2, (int) (sh() * .203f), Gravity.TOP | Gravity.LEFT, 12, Color.WHITE);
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
