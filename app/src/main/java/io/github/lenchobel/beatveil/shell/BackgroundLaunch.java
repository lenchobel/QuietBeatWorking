package io.github.lenchobel.beatveil.shell;

import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import java.lang.reflect.Method;

/**
 * Runs as the Shizuku shell user via `app_process` to start an activity behind the current task.
 * This class is kept by proguard-rules.pro and must not depend on Kotlin or app-only classes.
 */
@SuppressLint("PrivateApi")
public final class BackgroundLaunch {
    private BackgroundLaunch() {}

    public static void main(String[] args) {
        try {
            if (args.length < 1) {
                System.err.println("USAGE <pkg|pkg/component>");
                System.exit(2);
            }
            Looper.prepareMainLooper();
            String target = args[0];
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("systemMain").invoke(null);
            Context sys = (Context) at.getMethod("getSystemContext").invoke(thread);
            Intent intent;
            if (target.contains("/")) {
                String pkg = target.substring(0, target.indexOf('/'));
                String cls = target.substring(target.indexOf('/') + 1);
                if (cls.startsWith(".")) cls = pkg + cls;
                intent = new Intent(Intent.ACTION_MAIN);
                intent.addCategory(Intent.CATEGORY_LAUNCHER);
                intent.setComponent(new ComponentName(pkg, cls));
            } else {
                intent = sys.getPackageManager().getLaunchIntentForPackage(target);
            }
            if (intent == null) {
                System.err.println("NO_LAUNCH_INTENT");
                System.exit(2);
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NEW_DOCUMENT);
            Bundle options = ActivityOptions.makeTaskLaunchBehind().toBundle();
            Object service = Class.forName("android.app.ActivityTaskManager")
                    .getMethod("getService").invoke(null);
            Class<?> iface = Class.forName("android.app.IActivityTaskManager");
            Method chosen = null;
            for (Method m : iface.getMethods()) {
                if (!"startActivity".equals(m.getName())) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 11
                        && p[0].getName().equals("android.app.IApplicationThread")
                        && p[1] == String.class
                        && p[2] == String.class
                        && p[3] == Intent.class) {
                    chosen = m;
                    break;
                }
                if (p.length == 10
                        && p[0].getName().equals("android.app.IApplicationThread")
                        && p[1] == String.class
                        && p[2] == Intent.class) {
                    chosen = m;
                }
            }
            if (chosen == null) {
                System.err.println("NO_START_ACTIVITY");
                System.exit(3);
            }
            Object[] params;
            if (chosen.getParameterTypes().length == 11) {
                params = new Object[] {
                        null, "com.android.shell", null, intent, null, null, null, 0, 0, null, options
                };
            } else {
                params = new Object[] {
                        null, "com.android.shell", intent, null, null, null, 0, 0, null, options
                };
            }
            Object result = chosen.invoke(service, params);
            System.out.println("RESULT " + result);
            boolean ok = result instanceof Integer && ((Integer) result) == 0;
            System.exit(ok ? 0 : 4);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1);
        }
    }
}
