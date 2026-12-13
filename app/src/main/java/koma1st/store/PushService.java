package koma1st.store;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class PushService extends FirebaseMessagingService {
    @Override
    public void onMessageReceived(RemoteMessage m) {
        Map<String, String> d = m.getData();
        String from = d.get("sender") != null ? d.get("sender") : d.get("from"), body = d.get("body");
        if (from == null && body == null) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("msgs", "الرسائل", NotificationManager.IMPORTANCE_HIGH));
        }
        String uid = d.get("uid");
        boolean hasUid = uid != null && uid.matches("\\d+");
        int nid = hasUid ? (int) (Long.parseLong(uid) % 100000) + 1 : (int) (System.currentTimeMillis() % 100000);
        Intent it = new Intent(this, MainActivity.class).putExtra("url", MainActivity.SITE + (hasUid ? "#inbox/" + uid : "#inbox"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, nid, it, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "msgs") : new Notification.Builder(this);
        nb.setSmallIcon(R.drawable.ic_stat)
                .setLargeIcon(android.graphics.BitmapFactory.decodeResource(getResources(), R.mipmap.ic_launcher))
                .setColor(0xFFFF5A4E)
                .setShowWhen(true)
                .setContentTitle(from == null ? "رسالة جديدة" : from)
                .setContentText(body == null ? "" : body)
                .setStyle(new Notification.BigTextStyle().bigText(body == null ? "" : body))
                .setContentIntent(pi)
                .setAutoCancel(true);
        if (hasUid && Build.VERSION.SDK_INT >= 20) {
            android.app.RemoteInput ri = new android.app.RemoteInput.Builder("reply").setLabel("اكتب ردك").build();
            Intent ri2 = new Intent(this, ReplyReceiver.class).putExtra("uid", uid).putExtra("nid", nid);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent rp = PendingIntent.getBroadcast(this, nid, ri2, fl);
            Notification.Action act = new Notification.Action.Builder(R.drawable.ic_stat, "رد", rp).addRemoteInput(ri).build();
            nb.addAction(act);
        }
        nm.notify(nid, nb.build());
    }

    @Override
    public void onNewToken(String token) {
        // The token is registered with the site the next time the app opens.
    }
}
