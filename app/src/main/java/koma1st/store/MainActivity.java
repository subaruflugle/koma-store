package koma1st.store;

import android.Manifest;
import android.app.Activity;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.os.Build;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    static final String SITE = "https://koma1st.store/";
    static final String UPDATE_PAGE = SITE + "#app";
    static final String API = SITE + "api/app";

    WebView web;
    View updateView;
    ValueCallback<Uri[]> chooser;
    boolean blocked = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0A0608"));

        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setUserAgentString(s.getUserAgentString() + " KomaApp/1");
        s.setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setBackgroundColor(Color.parseColor("#0A0608"));

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                if (!failed) {
                    long wait = Math.max(0, 1800 - (android.os.SystemClock.uptimeMillis() - startAt));
                    splash.postDelayed(() -> { if (!failed) splash.setVisibility(View.GONE); }, wait);
                }
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) {
                if (r.isForMainFrame()) {
                    failed = true;
                    splashMsg.setText("لا يوجد اتصال بالإنترنت");
                    splashBtn.setVisibility(View.VISIBLE);
                    splashBar.setVisibility(View.GONE);
                    splash.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String host = u.getHost() == null ? "" : u.getHost();
                if ("https".equals(u.getScheme()) && (host.equals("koma1st.store") || host.equals("www.koma1st.store"))) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (ActivityNotFoundException ignored) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = cb;
                try {
                    startActivityForResult(p.createIntent(), 7);
                } catch (Exception e) {
                    chooser = null;
                    return false;
                }
                return true;
            }
        });

        splash = buildSplash();
        root.addView(splash, new FrameLayout.LayoutParams(-1, -1));
        updateView = buildUpdateView();
        updateView.setVisibility(View.GONE);
        root.addView(updateView, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        String go = getIntent().getStringExtra("url");
        if (b != null) web.restoreState(b); else web.loadUrl(go != null && go.startsWith(SITE) ? go : SITE);
        if (Build.VERSION.SDK_INT >= 26) {
            ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                    .createNotificationChannel(new android.app.NotificationChannel("msgs", "الرسائل", android.app.NotificationManager.IMPORTANCE_HIGH));
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9);
        }
        JobScheduler js = (JobScheduler) getSystemService(JOB_SCHEDULER_SERVICE);
        if (js != null) js.cancel(1);
    }

    View splash;
    TextView splashMsg;
    Button splashBtn;
    android.widget.ProgressBar splashBar;
    boolean failed = false;
    long startAt = android.os.SystemClock.uptimeMillis();

    View buildSplash() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#3A0A12"), Color.parseColor("#0A0608"), Color.parseColor("#2A0709")});
        l.setBackground(g);
        l.setClickable(true);
        android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageResource(R.drawable.logo);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        l.addView(iv, new LinearLayout.LayoutParams(dp(260), -2));
        TextView t = new TextView(this);
        t.setText("مرحباً في متجر كوما");
        t.setTextColor(Color.WHITE);
        t.setTextSize(24);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(14), 0, dp(4));
        l.addView(t);
        splashMsg = new TextView(this);
        splashMsg.setText("koma1st");
        splashMsg.setTextColor(Color.parseColor("#FF6B78"));
        splashMsg.setTextSize(15);
        l.addView(splashMsg);
        splashBar = new android.widget.ProgressBar(this);
        splashBar.getIndeterminateDrawable().setColorFilter(Color.parseColor("#E11D2E"), android.graphics.PorterDuff.Mode.SRC_IN);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(36), dp(36));
        bp.topMargin = dp(24);
        l.addView(splashBar, bp);
        splashBtn = new Button(this);
        splashBtn.setText("إعادة المحاولة");
        splashBtn.setAllCaps(false);
        splashBtn.setTextColor(Color.WHITE);
        splashBtn.setTypeface(Typeface.DEFAULT_BOLD);
        splashBtn.setStateListAnimator(null);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Color.parseColor("#E11D2E"));
        bg.setCornerRadius(dp(14));
        splashBtn.setBackground(bg);
        splashBtn.setVisibility(View.GONE);
        splashBtn.setOnClickListener(v -> {
            failed = false;
            splashMsg.setText("koma1st");
            splashBtn.setVisibility(View.GONE);
            splashBar.setVisibility(View.VISIBLE);
            web.reload();
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(200), dp(48));
        sp.topMargin = dp(20);
        l.addView(splashBtn, sp);
        return l;
    }

    TextView upTitle, upMsg;
    Button upBtn;
    LinearLayout upCard;

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    View buildUpdateView() {
        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(Color.parseColor("#CC000000"));
        scrim.setClickable(true);
        upCard = new LinearLayout(this);
        upCard.setOrientation(LinearLayout.VERTICAL);
        upCard.setGravity(Gravity.CENTER_HORIZONTAL);
        upCard.setPadding(dp(24), dp(28), dp(24), dp(24));
        upTitle = new TextView(this);
        upTitle.setText("تحديث مطلوب");
        upTitle.setTextSize(22);
        upTitle.setTypeface(Typeface.DEFAULT_BOLD);
        upTitle.setGravity(Gravity.CENTER);
        upMsg = new TextView(this);
        upMsg.setText("يوجد إصدار جديد من Koma Store. لازم تحدّث التطبيق من موقعنا الرسمي عشان تكمل الاستخدام.");
        upMsg.setTextSize(15);
        upMsg.setGravity(Gravity.CENTER);
        upMsg.setLineSpacing(0, 1.25f);
        upMsg.setPadding(0, dp(12), 0, dp(22));
        upBtn = new Button(this);
        upBtn.setText("تحديث من الموقع الرسمي");
        upBtn.setAllCaps(false);
        upBtn.setTextColor(Color.WHITE);
        upBtn.setTypeface(Typeface.DEFAULT_BOLD);
        upBtn.setStateListAnimator(null);
        upBtn.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(UPDATE_PAGE)));
            } catch (ActivityNotFoundException ignored) { }
        });
        upCard.addView(upTitle, new LinearLayout.LayoutParams(-1, -2));
        upCard.addView(upMsg, new LinearLayout.LayoutParams(-1, -2));
        upCard.addView(upBtn, new LinearLayout.LayoutParams(-1, dp(50)));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        lp.setMargins(dp(24), 0, dp(24), 0);
        scrim.addView(upCard, lp);
        styleUpdate(null);
        return scrim;
    }

    static int col(String[] a, int i, String def) {
        try {
            if (a != null && i < a.length) {
                String v = a[i].replace("\"", "").trim();
                if (v.startsWith("#")) return Color.parseColor(v);
            }
        } catch (Exception ignored) { }
        return Color.parseColor(def);
    }

    void styleUpdate(String csv) {
        String[] a = csv == null ? null : csv.split("\\|");
        int bg = col(a, 0, "#14090C"), fg = col(a, 1, "#FFFFFF"), ac = col(a, 2, "#FF5A4E"), ac2 = col(a, 3, "#FF9A4E"), ln = col(a, 4, "#3A1F24");
        android.graphics.drawable.GradientDrawable card = new android.graphics.drawable.GradientDrawable();
        card.setColor(bg);
        card.setCornerRadius(dp(26));
        card.setStroke(dp(1), ac);
        upCard.setBackground(card);
        upCard.setElevation(dp(16));
        upTitle.setTextColor(fg);
        upMsg.setTextColor((fg & 0x00FFFFFF) | 0xB3000000);
        android.graphics.drawable.GradientDrawable btn = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{ac, ac2});
        btn.setCornerRadius(dp(16));
        upBtn.setBackground(btn);
    }

    void showUpdate() {
        web.evaluateJavascript("(function(){var s=getComputedStyle(document.documentElement);return ['--bg','--fg','--accent','--accent2','--line'].map(function(k){return s.getPropertyValue(k).trim()}).join('|')})()", v -> {
            styleUpdate(v);
            updateView.setAlpha(0f);
            updateView.setVisibility(View.VISIBLE);
            upCard.setScaleX(0.9f);
            upCard.setScaleY(0.9f);
            updateView.animate().alpha(1f).setDuration(220).start();
            upCard.animate().scaleX(1f).scaleY(1f).setDuration(260).start();
        });
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String go = i.getStringExtra("url");
        if (go != null && go.startsWith(SITE)) web.loadUrl(go);
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkUpdate();
        registerPush();
    }

    void checkUpdate() {
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(API).openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String ln;
                while ((ln = r.readLine()) != null) sb.append(ln);
                r.close();
                String min = new JSONObject(sb.toString()).optString("min", "0.0.0");
                final boolean need = cmp(myVersion(), min) < 0;
                runOnUiThread(() -> {
                    blocked = need;
                    if (need) { if (updateView.getVisibility() != View.VISIBLE) showUpdate(); }
                    else updateView.setVisibility(View.GONE);
                });
            } catch (Exception ignored) { }
        }).start();
    }

    void registerPush() {
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken().addOnSuccessListener(t -> {
                if (t == null) return;
                final String ck = CookieManager.getInstance().getCookie(SITE);
                if (ck == null || !ck.contains("sid=")) return;
                new Thread(() -> {
                    try {
                        HttpURLConnection c = (HttpURLConnection) new URL(SITE + "api/push").openConnection();
                        c.setRequestMethod("POST");
                        c.setDoOutput(true);
                        c.setConnectTimeout(8000);
                        c.setReadTimeout(8000);
                        c.setRequestProperty("Cookie", ck);
                        c.setRequestProperty("x-req", "1");
                        c.setRequestProperty("Origin", "https://koma1st.store");
                        c.setRequestProperty("Content-Type", "application/json");
                        c.getOutputStream().write(("{\"token\":\"" + t + "\"}").getBytes("UTF-8"));
                        c.getResponseCode();
                        c.disconnect();
                    } catch (Exception ignored) { }
                }).start();
            });
        } catch (Exception ignored) { }
    }

    String myVersion() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "0.0.0"; }
    }

    static int cmp(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    static int num(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9]", "")); } catch (Exception e) { return 0; }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent d) {
        if (req == 7 && chooser != null) {
            chooser.onReceiveValue(res == RESULT_OK && d != null ? new Uri[]{d.getData()} : null);
            chooser = null;
            return;
        }
        super.onActivityResult(req, res, d);
    }

    @Override
    protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        web.saveState(o);
    }

    @Override
    public void onBackPressed() {
        if (blocked) { moveTaskToBack(true); return; }
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
