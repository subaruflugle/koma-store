package koma1st.store;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class NotifyJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters p) {
        new Thread(() -> {
            try { run(); } catch (Exception ignored) { }
            jobFinished(p, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) { return true; }

    void run() throws Exception {
        final String[] ck = new String[1];
        final CountDownLatch l = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(() -> {
            try { ck[0] = CookieManager.getInstance().getCookie(MainActivity.SITE); } catch (Exception ignored) { }
            l.countDown();
        });
        l.await(10, TimeUnit.SECONDS);
        if (ck[0] == null || !ck[0].contains("sid=")) return;

        SharedPreferences sp = getSharedPreferences("n", MODE_PRIVATE);
        long since = sp.getLong("last", -1);
        HttpURLConnection c = (HttpURLConnection) new URL(MainActivity.SITE + "api/notify" + (since >= 0 ? "?since=" + since : "")).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Cookie", ck[0]);
        c.setRequestProperty("x-req", "1");
        if (c.getResponseCode() != 200) return;
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String ln;
        while ((ln = r.readLine()) != null) sb.append(ln);
        r.close();
        JSONObject j = new JSONObject(sb.toString());
        long last = j.getLong("last");
        JSONArray items = j.optJSONArray("items");
        if (since >= 0 && items != null && items.length() > 0) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel("msgs", "الرسائل", NotificationManager.IMPORTANCE_HIGH));
            }
            Intent it = new Intent(this, MainActivity.class).putExtra("url", MainActivity.SITE + "#inbox")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            for (int i = items.length() - 1; i >= 0; i--) {
                JSONObject m = items.getJSONObject(i);
                Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "msgs") : new Notification.Builder(this);
                nb.setSmallIcon(android.R.drawable.stat_notify_chat)
                        .setContentTitle(m.optString("from", "رسالة جديدة"))
                        .setContentText(m.optString("body", ""))
                        .setStyle(new Notification.BigTextStyle().bigText(m.optString("body", "")))
                        .setContentIntent(pi)
                        .setAutoCancel(true);
                nm.notify(1000 + m.optInt("id") % 100000, nb.build());
            }
        }
        sp.edit().putLong("last", last).apply();
    }
}
