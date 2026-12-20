package com.fm.pro;

import android.app.Application;
import android.content.Context;

public class App extends Application {
    static Context ctx;
    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(base); ctx = base; }

    @Override public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            Engine.saveCrash(this, e);
            if (old != null) old.uncaughtException(t, e);
        });
    }
}
