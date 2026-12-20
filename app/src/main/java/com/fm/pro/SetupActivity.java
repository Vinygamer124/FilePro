package com.fm.pro;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.*;

public class SetupActivity extends Activity {
    private TextView status; private ProgressBar bar; private Button retry;

    private LinearLayout root() {
        getWindow().setStatusBarColor(Color.parseColor("#1B1B1F"));
        getWindow().setNavigationBarColor(Color.parseColor("#1B1B1F"));
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER);
        l.setPadding(48, 96, 48, 48); l.setBackgroundColor(Color.parseColor("#1B1B1F"));
        return l;
    }

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        File cf = new File(getFilesDir(), "crash.txt");
        if (cf.exists()) { showCrash(cf); return; }
        LinearLayout l = root();
        TextView t = new TextView(this); t.setText("File Pro"); t.setTextSize(30); t.setTextColor(Color.parseColor("#D6E3FF"));
        status = new TextView(this); status.setTextColor(Color.parseColor("#C4C6D0")); status.setPadding(0, 32, 0, 24);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(1000);
        retry = new Button(this); retry.setText("Thử lại"); retry.setVisibility(View.GONE);
        retry.setOnClickListener(v -> start());
        l.addView(t); l.addView(status); l.addView(bar, new LinearLayout.LayoutParams(-1, -2)); l.addView(retry);
        setContentView(l);
        start();
    }

    private void showCrash(File cf) {
        String txt;
        try (BufferedReader r = new BufferedReader(new FileReader(cf))) {
            StringBuilder sb = new StringBuilder(); String ln; while ((ln = r.readLine()) != null && sb.length() < 12000) sb.append(ln).append('\n');
            txt = sb.toString();
        } catch (Exception e) { txt = String.valueOf(e); }
        final String log = txt;
        LinearLayout l = root(); l.setGravity(Gravity.TOP);
        TextView t = new TextView(this); t.setText("Engine bị lỗi khi chạy"); t.setTextSize(22); t.setTextColor(Color.parseColor("#FFB4AB"));
        TextView m = new TextView(this); m.setText(log); m.setTextSize(10); m.setTypeface(Typeface.MONOSPACE); m.setTextColor(Color.parseColor("#C4C6D0")); m.setTextIsSelectable(true);
        ScrollView sv = new ScrollView(this); sv.addView(m);
        Button copy = new Button(this); copy.setText("Sao chép lỗi");
        copy.setOnClickListener(v -> { ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("crash", log)); Toast.makeText(this, "Đã sao chép", Toast.LENGTH_SHORT).show(); });
        Button again = new Button(this); again.setText("Thử mở lại");
        again.setOnClickListener(v -> { cf.delete(); launch(); });
        Button redo = new Button(this); redo.setText("Tải lại engine");
        redo.setOnClickListener(v -> { cf.delete(); Engine.reset(); Engine.deleteRec(Engine.dir(this).getParentFile()); recreate(); });
        l.addView(t); l.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f)); l.addView(copy); l.addView(again); l.addView(redo);
        setContentView(l);
    }

    private void launch() {
        Intent i = new Intent(getIntent());
        i.setClassName(getPackageName(), "com.fm.engine.MainActivity");
        startActivity(i); finish();
    }

    private void start() {
        retry.setVisibility(View.GONE); bar.setIndeterminate(true);
        status.setText("Đang cài đặt tài nguyên lần đầu…");
        new Thread(() -> {
            try {
                Engine.install(getApplicationContext(), (d, t) -> runOnUiThread(() -> {
                    if (t > 0) { bar.setIndeterminate(false); bar.setProgress((int) (d * 1000 / t)); }
                    status.setText("Đang tải engine… " + (d >> 20) + (t > 0 ? " / " + (t >> 20) : "") + " MB");
                }));
                Engine.reset();
                runOnUiThread(this::launch);
            } catch (Exception e) {
                runOnUiThread(() -> { status.setText("Lỗi: " + e.getMessage()); retry.setVisibility(View.VISIBLE); });
            }
        }).start();
    }
}
