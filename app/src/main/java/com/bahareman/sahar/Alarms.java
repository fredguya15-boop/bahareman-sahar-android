package com.bahareman.sahar;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

/** Stores the reminder list sent by the web app and arms one exact alarm per reminder. */
final class Alarms {

    static final String ACTION = "com.bahareman.sahar.REMIND";
    private static final String PREFS = "bsh_reminders";

    private Alarms() {
    }

    static void save(Context c, String json) {
        String v = "[]";
        try {
            v = new JSONArray(json).toString();
        } catch (Exception ignored) {
        }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("list", v).apply();
    }

    static JSONArray load(Context c) {
        try {
            return new JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("list", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static JSONObject find(Context c, String id) {
        JSONArray a = load(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) {
                return o;
            }
        }
        return null;
    }

    private static PendingIntent firePi(Context c, String id, int flags) {
        Intent i = new Intent(c, Reminders.class)
                .setAction(ACTION)
                .setData(Uri.parse("sahar://reminder/" + Uri.encode(id)))
                .putExtra("id", id);
        return PendingIntent.getBroadcast(c, 0, i, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    static void rescheduleAll(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Set<String> old = new HashSet<String>(p.getStringSet("ids", new HashSet<String>()));
        for (String id : old) {
            cancel(c, am, id);
        }
        Set<String> now = new HashSet<String>();
        JSONArray a = load(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String id = o.optString("id", "");
            if (id.isEmpty()) {
                continue;
            }
            if (schedule(c, am, o)) {
                now.add(id);
            }
        }
        p.edit().putStringSet("ids", now).apply();
    }

    static void rescheduleOne(Context c, String id) {
        JSONObject o = find(c, id);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (o != null && am != null) {
            schedule(c, am, o);
        }
    }

    private static void cancel(Context c, AlarmManager am, String id) {
        PendingIntent pi = firePi(c, id, PendingIntent.FLAG_NO_CREATE);
        if (pi != null) {
            am.cancel(pi);
            pi.cancel();
        }
    }

    private static boolean schedule(Context c, AlarmManager am, JSONObject o) {
        String id = o.optString("id", "");
        long when = nextTime(o.optString("t", ""), o.optString("d", ""));
        if (when <= 0) {
            return false;
        }
        PendingIntent pi = firePi(c, id, PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            if (isAlarm(id, o)) {
                Intent open = new Intent(c, MainActivity.class)
                        .putExtra("url", o.optString("url", ""))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent show = PendingIntent.getActivity(c, 1, open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(when, show), pi);
            } else if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            }
            return true;
        } catch (SecurityException e) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
                return true;
            } catch (Exception e2) {
                return false;
            }
        }
    }

    static boolean isAlarm(String id, JSONObject o) {
        return "bsh-wake".equals(id) || (o != null && o.optBoolean("alarm", false));
    }

    /** Next moment for "HH:MM" (every day), or the given YYYY-MM-DD once. -1 when there is none. */
    static long nextTime(String t, String d) {
        try {
            String[] hm = t.split(":");
            int h = Integer.parseInt(hm[0].trim());
            int m = Integer.parseInt(hm[1].trim());
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            cal.set(Calendar.HOUR_OF_DAY, h);
            cal.set(Calendar.MINUTE, m);
            if (d != null && d.length() == 10) {
                cal.set(Integer.parseInt(d.substring(0, 4)), Integer.parseInt(d.substring(5, 7)) - 1,
                        Integer.parseInt(d.substring(8, 10)));
                return cal.getTimeInMillis() > System.currentTimeMillis() ? cal.getTimeInMillis() : -1;
            }
            if (cal.getTimeInMillis() <= System.currentTimeMillis() + 2000) {
                cal.add(Calendar.DAY_OF_MONTH, 1);
            }
            return cal.getTimeInMillis();
        } catch (Exception e) {
            return -1;
        }
    }
}
