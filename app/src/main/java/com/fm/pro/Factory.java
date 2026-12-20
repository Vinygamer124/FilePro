package com.fm.pro;

import android.app.Activity;
import android.app.AppComponentFactory;
import android.content.Intent;
import java.io.File;

/** Activities in package com.fm.engine are created from the downloaded engine; on missing engine or a previous crash we show SetupActivity. */
public class Factory extends AppComponentFactory {
    @Override
    public Activity instantiateActivity(ClassLoader cl, String name, Intent intent)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (name.startsWith("com.fm.engine.")) {
            if (!new File(App.ctx.getFilesDir(), "crash.txt").exists()) {
                try {
                    ClassLoader e = Engine.load(App.ctx);
                    if (e != null) return (Activity) e.loadClass(name).newInstance();
                } catch (Throwable t) { Engine.saveCrash(App.ctx, t); }
            }
            return new SetupActivity();
        }
        return super.instantiateActivity(cl, name, intent);
    }
}
