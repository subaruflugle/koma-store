package koma1st.store;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.webkit.CookieManager;

import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;

public class ReplyReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context ctx, Intent i) {
        Bundle r = RemoteInput.getResultsFromIntent(i);
        CharSequence t = r == null ? null : r.getCharSequence("reply");
        final String uid = i.getStringExtra("uid");
        final int nid = i.getIntExtra("nid", 0);
        if (t == null || uid == null || t.toString().trim().isEmpty()) return;
        final String text = t.toString().trim();
        final PendingResult pr = goAsync();
        new Thread(() -> {
            boolean ok = false;
            try {
                String ck = CookieManager.getInstance().getCookie(MainActivity.SITE);
                if (ck != null && ck.contains("sid=")) {
                    HttpURLConnection c = (HttpURLConnection) new URL(MainActivity.SITE + "api/msg").openConnection();
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(10000);
                    c.setRequestProperty("Cookie", ck);
                    c.setRequestProperty("x-req", "1");
                    c.setRequestProperty("Origin", "https://koma1st.store");
                    c.setRequestProperty("Content-Type", "application/json");
                    JSONObject j = new JSONObject();
                    j.put("to", Long.parseLong(uid));
                    j.put("body", text);
                    c.getOutputStream().write(j.toString().getBytes("UTF-8"));
                    ok = c.getResponseCode() == 200;
                    c.disconnect();
                }
            } catch (Exception ignored) { }
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (ok) {
                nm.cancel(nid);
            } else {
                Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, "msgs") : new Notification.Builder(ctx);
                nb.setSmallIcon(R.drawable.ic_stat).setContentTitle("تعذّر إرسال الرد")
                        .setContentText("افتح التطبيق وأعد المحاولة").setAutoCancel(true);
                nm.notify(nid, nb.build());
            }
            pr.finish();
        }).start();
    }
}
