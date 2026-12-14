package com.bahareman.sahar;

import android.webkit.JavascriptInterface;

/** window.BhNative: the same small contract the other Bahareman Android apps use. */
public class Bridge {

    private final MainActivity act;

    Bridge(MainActivity a) {
        act = a;
    }

    @JavascriptInterface
    public String version() {
        return act.versionName();
    }

    /** Replaces the whole list of daily reminders: [{id, t:"HH:MM", title, body, url, alarm?}] */
    @JavascriptInterface
    public void setReminders(String json) {
        Alarms.save(act, json);
        Alarms.rescheduleAll(act);
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.ensureNotifPermission();
            }
        });
    }

    @JavascriptInterface
    public String notifState() {
        return act.notifGranted() ? "granted" : "denied";
    }

    @JavascriptInterface
    public void askNotif() {
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.ensureNotifPermission();
            }
        });
    }

    @JavascriptInterface
    public void testNotif() {
        Reminders.post(act, "bsh-test", "آزمایش یادآور سحرخیزی",
                "اگر این پیام را می‌بینی، یادآورها روی این گوشی کار می‌کنند.", MainActivity.HOME, false);
    }
}
