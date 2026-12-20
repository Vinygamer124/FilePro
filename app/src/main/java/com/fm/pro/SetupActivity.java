package com.fm.pro;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

public class SetupActivity extends Activity {
    private TextView status; private ProgressBar bar; private Button retry;

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        getWindow().setStatusBarColor(Color.parseColor("#1B1B1F"));
        getWindow().setNavigationBarColor(Color.parseColor("#1B1B1F"));
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER);
        l.setPadding(64, 64, 64, 64); l.setBackgroundColor(Color.parseColor("#1B1B1F"));
        TextView t = new TextView(this); t.setText("File Pro"); t.setTextSize(30); t.setTextColor(Color.parseColor("#D6E3FF"));
        status = new TextView(this); status.setTextColor(Color.parseColor("#C4C6D0")); status.setPadding(0, 32, 0, 24);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(1000);
        retry = new Button(this); retry.setText("Thử lại"); retry.setVisibility(View.GONE);
        retry.setOnClickListener(v -> start());
        l.addView(t); l.addView(status); l.addView(bar, new LinearLayout.LayoutParams(-1, -2)); l.addView(retry);
        setContentView(l);
        start();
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
                runOnUiThread(() -> {
                    Intent i = new Intent(getIntent());
                    i.setClassName(getPackageName(), "com.fm.engine.MainActivity");
                    startActivity(i); finish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> { status.setText("Lỗi: " + e.getMessage()); retry.setVisibility(View.VISIBLE); });
            }
        }).start();
    }
}
