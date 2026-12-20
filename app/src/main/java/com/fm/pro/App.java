package com.fm.pro;

import android.app.Application;
import android.content.Context;

public class App extends Application {
    static Context ctx;
    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(base); ctx = base; }
}
