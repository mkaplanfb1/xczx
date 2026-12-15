package com.mesut.refreshcontrol;

import android.app.Activity;
import android.os.Bundle;
import android.view.Display;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.graphics.Typeface;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Locale;
import java.util.TreeSet;

public class MainActivity extends Activity {
    private TextView status, details;
    private Spinner rates;
    private final ArrayList<Float> supported = new ArrayList<>();
    private android.content.SharedPreferences prefs;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("backup", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(28, 36, 28, 28);
        root.setBackgroundColor(0xFF101827);
        TextView title = new TextView(this); title.setText("REFRESH CONTROL"); title.setTextColor(0xFFFFFFFF); title.setTextSize(23); title.setTypeface(null, Typeface.BOLD);
        root.addView(title);
        status = new TextView(this); status.setTextColor(0xFF66D9EF); status.setTextSize(18); status.setPadding(0,28,0,14); root.addView(status);
        details = new TextView(this); details.setTextColor(0xFFD1D5DB); details.setTextSize(14); root.addView(details);
        rates = new Spinner(this); rates.setPadding(0,24,0,24); root.addView(rates);
        Button refresh = button("YENİDEN TARA"); root.addView(refresh); refresh.setOnClickListener(v -> scan());
        Button apply = button("SEÇİLİ HIZI UYGULA"); root.addView(apply); apply.setOnClickListener(v -> applyRate());
        Button restore = button("ÖNCEKİ AYARLARI GERİ YÜKLE"); root.addView(restore); restore.setOnClickListener(v -> restore());
        TextView note = new TextView(this); note.setTextColor(0xFF9CA3AF); note.setTextSize(12); note.setPadding(0,24,0,0);
        note.setText("Yalnızca Android'in bildirdiği modlar listelenir. Root gerekir. Panel/çekirdek zamanlamasına müdahale edilmez."); root.addView(note);
        setContentView(root); scan();
    }
    private Button button(String s) { Button b = new Button(this); b.setText(s); b.setAllCaps(false); return b; }
    private String root(String cmd) {
        try {
            Process p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder out = new StringBuilder(); String line; while ((line=r.readLine())!=null) out.append(line).append('\n');
            int code = p.waitFor(); return code==0 ? out.toString().trim() : "ROOT_ERROR: "+out;
        } catch(Exception e) { return "ERROR: "+e.getMessage(); }
    }
    private void scan() {
        supported.clear();
        Display d = getWindowManager().getDefaultDisplay();
        Display.Mode[] modes = d.getSupportedModes();
        TreeSet<Integer> unique = new TreeSet<>();
        for (Display.Mode m : modes) unique.add(Math.round(m.getRefreshRate()));
        for (Integer x : unique) supported.add((float)x);
        ArrayList<String> labels = new ArrayList<>();
        for (Float f : supported) labels.add(String.format(Locale.US, "%.0f Hz", f));
        if (labels.isEmpty()) labels.add("Mod bilgisi alınamadı");
        rates.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        String dump = root("id");
        status.setText("Aktif mod: "+String.format(Locale.US,"%.2f Hz", d.getMode().getRefreshRate()));
        details.setText("Android'in sunduğu modlar: "+labels+"\n\nRoot kontrolü: "+(dump.startsWith("ROOT_ERROR")||dump.startsWith("ERROR")?"başarısız":"erişildi")+"\n\nTek mod varsa hız artırma/azaltma mümkün değildir.");
    }
    private void applyRate() {
        if (supported.isEmpty()) { status.setText("Desteklenen mod bulunamadı; işlem yapılmadı."); return; }
        if (supported.size() == 1) { status.setText("Cihaz yalnızca tek mod bildiriyor: " + String.format(Locale.US, "%.0f Hz", supported.get(0)) + ". Ayarlar değiştirilmedi."); return; }
        float selected = supported.get(Math.max(0, rates.getSelectedItemPosition()));
        String oldPeak = root("settings get system peak_refresh_rate");
        String oldMin = root("settings get system min_refresh_rate");
        if (!prefs.contains("saved")) prefs.edit().putString("peak", oldPeak).putString("min", oldMin).putBoolean("saved", true).apply();
        String value = String.format(Locale.US, "%.2f", selected);
        String result = root("settings put system peak_refresh_rate "+value+" && settings put system min_refresh_rate "+value);
        if (result.startsWith("ROOT_ERROR")||result.startsWith("ERROR")) status.setText("Uygulanamadı: "+result);
        else { status.setText("İstek gönderildi: "+value+" Hz. Aktif modu yeniden kontrol edin."); scan(); }
    }
    private void restore() {
        if (!prefs.getBoolean("saved", false)) { status.setText("Geri yüklenecek yedek yok."); return; }
        String peak=prefs.getString("peak","null"), min=prefs.getString("min","null");
        String cmd = "if [ '"+peak+"' = 'null' ]; then settings delete system peak_refresh_rate; else settings put system peak_refresh_rate '"+peak+"'; fi; "+
                     "if [ '"+min+"' = 'null' ]; then settings delete system min_refresh_rate; else settings put system min_refresh_rate '"+min+"'; fi";
        String r=root(cmd); status.setText(r.startsWith("ERROR")||r.startsWith("ROOT_ERROR")?"Geri yükleme başarısız: "+r:"Önceki ayarlar geri yüklendi."); scan();
    }
}
