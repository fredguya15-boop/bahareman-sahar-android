package com.bahareman.sahar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import org.json.JSONObject;

/** Fires the reminder notification, re-arms tomorrow's alarm, and re-arms everything after reboot. */
public class Reminders extends BroadcastReceiver {

    @Override
    public void onReceive(Context c, Intent i) {
        String a = i == null || i.getAction() == null ? "" : i.getAction();
        if (Alarms.ACTION.equals(a)) {
            String id = i.getStringExtra("id");
            if (id == null) {
                return;
            }
            JSONObject o = Alarms.find(c, id);
            if (o != null) {
                post(c, id, o.optString("title", "سحرخیزی بهارمن"), o.optString("body", ""),
                        o.optString("url", ""), Alarms.isAlarm(id, o));
            }
            Alarms.rescheduleOne(c, id);
        } else {
            Alarms.rescheduleAll(c);
        }
    }

    @SuppressWarnings("deprecation")
    static void post(Context c, String id, String title, String body, String url, boolean alarm) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        Uri snd = RingtoneManager.getDefaultUri(alarm ? RingtoneManager.TYPE_ALARM : RingtoneManager.TYPE_NOTIFICATION);
        if (snd == null) {
            snd = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        }
        long[] vib = new long[]{0, 600, 300, 600, 300, 900};
        String ch = alarm ? "bsh_wake" : "bsh_soft";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel nc = new NotificationChannel(ch,
                    alarm ? "زنگ بیداری سحرخیزی" : "یادآور شب سحرخیزی", NotificationManager.IMPORTANCE_HIGH);
            nc.setSound(snd, new AudioAttributes.Builder()
                    .setUsage(alarm ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            nc.enableVibration(true);
            nc.setVibrationPattern(vib);
            nc.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(nc);
        }
        Intent open = new Intent(c, MainActivity.class)
                .putExtra("url", url == null ? "" : url)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, Math.abs(id.hashCode()), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, ch) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setCategory(alarm ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC);
        if (Build.VERSION.SDK_INT < 26) {
            b.setPriority(Notification.PRIORITY_HIGH);
            b.setSound(snd);
            b.setVibrate(vib);
        }
        if (alarm) {
            b.setFullScreenIntent(pi, true);
            if (Build.VERSION.SDK_INT >= 26) {
                b.setTimeoutAfter(10 * 60 * 1000L);
            }
        }
        Notification n = b.build();
        if (alarm) {
            n.flags |= Notification.FLAG_INSISTENT;
        }
        try {
            nm.notify(Math.abs(id.hashCode()), n);
        } catch (SecurityException ignored) {
        }
    }
}
