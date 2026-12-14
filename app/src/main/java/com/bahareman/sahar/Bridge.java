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
        if (!act.trusted()) return "";
        return act.versionName();
    }

    /** Replaces the whole list of daily reminders: [{id, t:"HH:MM", title, body, url, alarm?}] */
    @JavascriptInterface
    public void setReminders(String json) {
        if (!act.trusted()) return;
        Alarms.save(act, json);
        Alarms.rescheduleAll(act);
        final boolean hasAlarm = json != null && (json.contains("bsh-wake") || json.contains("\"alarm\":true"));
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.ensureNotifPermission();
                if (hasAlarm) act.ensureExactAlarm();
            }
        });
    }

    @JavascriptInterface
    public String notifState() {
        if (!act.trusted()) return "";
        return act.notifGranted() ? "granted" : "denied";
    }

    @JavascriptInterface
    public void askNotif() {
        if (!act.trusted()) return;
        act.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                act.ensureNotifPermission();
            }
        });
    }

    @JavascriptInterface
    public void testNotif() {
        if (!act.trusted()) return;
        Reminders.post(act, "bsh-test", "آزمایش یادآور سحرخیزی",
                "اگر این پیام را می‌بینی، یادآورها روی این گوشی کار می‌کنند.", MainActivity.HOME, false);
    }
}
