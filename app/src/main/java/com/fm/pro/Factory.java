package com.fm.pro;

import android.app.Activity;
import android.app.AppComponentFactory;
import android.content.Intent;

/** Activities in package com.fm.engine are created from the downloaded engine; if it is missing we show the installer. */
public class Factory extends AppComponentFactory {
    @Override
    public Activity instantiateActivity(ClassLoader cl, String name, Intent intent)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (name.startsWith("com.fm.engine.")) {
            ClassLoader e = Engine.load(App.ctx);
            if (e != null) return (Activity) e.loadClass(name).newInstance();
            return new SetupActivity();
        }
        return super.instantiateActivity(cl, name, intent);
    }
}
