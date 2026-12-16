package com.khadama.forsearch;
import android.app.Activity; import android.content.*; import android.graphics.Color;
import android.graphics.drawable.*; import android.os.Bundle; import android.provider.Settings;
import android.view.*; import android.widget.*;

public class MainActivity extends Activity {
    SharedPreferences p; LinearLayout box;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("s", 0);
        getWindow().setBackgroundDrawable(new ColorDrawable(0xF02B2B2E));
        box = new LinearLayout(this); box.setOrientation(1); box.setPadding(48, 120, 48, 80);
        text("for search", 30); text("by khadama", 14);
        Button a = new Button(this); a.setText("Atur izin aksesibilitas");
        a.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        box.addView(a);
        toggle("Sembunyikan bubble", "hide");
        toggle("Mode volume tekan 2x (mati = mode bubble)", "volume");
        toggle("Pakai volume atas (mati = volume bawah)", "up");
        toggle("Mode foto ke Google Lens (mati = mode teks ke Google AI)", "photo");
        slider("Ukuran bubble (dp)", "bubble", 36, 90, 56);
        slider("Ukuran menu bubble (dp)", "menu", 60, 120, 80);
        slider("Ukuran circle to search (%)", "circle", 30, 95, 70);
        slider("Ukuran jendela (%)", "window", 40, 95, 75);
        slider("DPI jendela", "dpi", 160, 560, 320);
        ScrollView s = new ScrollView(this); s.addView(box); setContentView(s);
    }
    void text(String t, int size) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(size); v.setTextColor(Color.WHITE);
        v.setPadding(0, 24, 0, 8); box.addView(v);
    }
    void toggle(String t, String key) {
        Switch s = new Switch(this); s.setText(t); s.setTextColor(Color.WHITE); s.setPadding(0, 28, 0, 28);
        s.setChecked(p.getBoolean(key, false));
        s.setOnCheckedChangeListener((v, c) -> p.edit().putBoolean(key, c).apply());
        box.addView(s);
    }
    void slider(String t, String key, int min, int max, int def) {
        text(t + ": " + p.getInt(key, def), 15);
        TextView label = (TextView) box.getChildAt(box.getChildCount() - 1);
        SeekBar s = new SeekBar(this); s.setMin(min); s.setMax(max); s.setProgress(p.getInt(key, def));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar v, int n, boolean u) { label.setText(t + ": " + n); }
            public void onStartTrackingTouch(SeekBar v) {}
            public void onStopTrackingTouch(SeekBar v) { p.edit().putInt(key, v.getProgress()).apply(); }
        });
        box.addView(s);
    }
}
