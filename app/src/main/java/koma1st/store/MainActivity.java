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
import android.webkit.PermissionRequest;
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
import java.util.ArrayList;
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
        s.setLoadsImagesAutomatically(true);
        s.setBlockNetworkImage(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
        s.setAllowFileAccess(false);
        s.setUserAgentString(s.getUserAgentString() + " KomaApp/1");
        s.setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptCookie(true);
        web.clearCache(true);
        web.setHorizontalScrollBarEnabled(false);
        web.setBackgroundColor(Color.parseColor("#0A0608"));

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                v.scrollTo(0, 0);
                v.evaluateJavascript("(function(){document.documentElement.scrollLeft=0;document.body.scrollLeft=0;window.scrollTo(0,0)})()", null);
                if (!failed) {
                    long wait = Math.max(0, 1800 - (android.os.SystemClock.uptimeMillis() - startAt));
                    splash.postDelayed(() -> { if (!failed) splash.setVisibility(View.GONE); }, wait);
                    v.postDelayed(MainActivity.this::requestNotificationPermissionIfNeeded, 2500);
                }
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) {
                if (r.isForMainFrame()) {
                    failed = true;
                    splashMsg.setText("لا يوجد اتصال بالإنترنت");
                    splashMsg.setVisibility(View.VISIBLE);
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
            public void onPermissionRequest(final PermissionRequest req) {
                runOnUiThread(() -> requestWebPermissions(req));
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest req) {
                if (pendingPerm == req) {
                    pendingPerm = null;
                    pendingWebResources.clear();
                }
            }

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
        JobScheduler js = (JobScheduler) getSystemService(JOB_SCHEDULER_SERVICE);
        if (js != null) js.cancel(1);
    }

    private static final int WEB_PERMISSION_REQUEST = 11;
    PermissionRequest pendingPerm;
    ArrayList<String> pendingWebResources = new ArrayList<>();
    boolean notificationPrompted = false;

    void requestWebPermissions(PermissionRequest req) {
        Uri origin = req.getOrigin();
        String host = origin == null || origin.getHost() == null ? "" : origin.getHost();
        if (origin == null || !"https".equals(origin.getScheme()) ||
                !("koma1st.store".equals(host) || "www.koma1st.store".equals(host))) {
            req.deny();
            return;
        }

        ArrayList<String> resources = new ArrayList<>();
        ArrayList<String> androidPermissions = new ArrayList<>();
        for (String resource : req.getResources()) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                resources.add(resource);
                androidPermissions.add(Manifest.permission.RECORD_AUDIO);
            } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                resources.add(resource);
                androidPermissions.add(Manifest.permission.CAMERA);
            } else {
                req.deny();
                return;
            }
        }
        if (resources.isEmpty()) {
            req.deny();
            return;
        }

        ArrayList<String> missing = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 23) {
            for (String permission : androidPermissions) {
                if (checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED && !missing.contains(permission)) {
                    missing.add(permission);
                }
            }
        }
        if (missing.isEmpty()) {
            req.grant(resources.toArray(new String[0]));
            return;
        }
        if (pendingPerm != null) {
            req.deny();
            return;
        }
        pendingPerm = req;
        pendingWebResources = resources;
        requestPermissions(missing.toArray(new String[0]), WEB_PERMISSION_REQUEST);
    }

    void requestNotificationPermissionIfNeeded() {
        if (notificationPrompted || pendingPerm != null) return;
        notificationPrompted = true;
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == WEB_PERMISSION_REQUEST && pendingPerm != null) {
            PermissionRequest response = pendingPerm;
            ArrayList<String> grantedResources = new ArrayList<>();
            for (String resource : pendingWebResources) {
                String permission = PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)
                        ? Manifest.permission.RECORD_AUDIO : Manifest.permission.CAMERA;
                if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    grantedResources.add(resource);
                }
            }
            pendingPerm = null;
            pendingWebResources.clear();
            try {
                if (grantedResources.isEmpty()) response.deny();
                else response.grant(grantedResources.toArray(new String[0]));
            } catch (IllegalStateException ignored) { }
            web.postDelayed(this::requestNotificationPermissionIfNeeded, 1200);
        }
    }

    View splash;
    TextView splashMsg;
    Button splashBtn;
    android.widget.ProgressBar splashBar;
    boolean failed = false;
    long startAt = android.os.SystemClock.uptimeMillis();

    static class GradMask extends View {
        android.graphics.Bitmap bmp;
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        GradMask(android.content.Context c, int res) {
            super(c);
            bmp = android.graphics.BitmapFactory.decodeResource(c.getResources(), res);
        }
        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            if (bmp == null) return;
            int w = getWidth(), h = getHeight();
            int n = cv.saveLayer(0, 0, w, h, null);
            cv.drawBitmap(bmp, null, new android.graphics.Rect(0, 0, w, h), p);
            android.graphics.Paint g = new android.graphics.Paint();
            g.setShader(new android.graphics.LinearGradient(0, 0, w, h, Color.parseColor("#E11D2E"), Color.parseColor("#FF6A3D"), android.graphics.Shader.TileMode.CLAMP));
            g.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN));
            cv.drawRect(0, 0, w, h, g);
            cv.restoreToCount(n);
        }
    }

    View buildSplash() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#3A0A12"), Color.parseColor("#0A0608"), Color.parseColor("#2A0709")});
        l.setBackground(g);
        l.setClickable(true);

        FrameLayout box = new FrameLayout(this);
        GradMask gm = new GradMask(this, R.drawable.mask);
        box.addView(gm, new FrameLayout.LayoutParams(dp(300), dp(124), Gravity.CENTER));
        final TextView star = new TextView(this);
        star.setText("★");
        star.setTextSize(26);
        star.setTextColor(Color.parseColor("#FFD27A"));
        star.setShadowLayer(18, 0, 0, Color.parseColor("#FF6A3D"));
        box.addView(star, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        l.addView(box, new LinearLayout.LayoutParams(dp(340), dp(190)));

        android.animation.ObjectAnimator fl = android.animation.ObjectAnimator.ofFloat(box, "translationY", -dp(10), dp(10));
        fl.setDuration(1700);
        fl.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        fl.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        fl.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        fl.start();
        android.animation.ValueAnimator orb = android.animation.ValueAnimator.ofFloat(0f, 6.2832f);
        orb.setDuration(3200);
        orb.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        orb.setInterpolator(new android.view.animation.LinearInterpolator());
        orb.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            star.setTranslationX((float) Math.cos(t) * dp(150));
            star.setTranslationY((float) Math.sin(t) * dp(50));
            star.setRotation(t * 57.3f);
        });
        orb.start();

        TextView t = new TextView(this);
        t.setText("KOMA يرحب بكم ♥");
        t.setTextColor(Color.WHITE);
        t.setTextSize(40);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(24, 0, 0, Color.parseColor("#E11D2E"));
        t.setPadding(dp(16), dp(20), dp(16), 0);
        l.addView(t, new LinearLayout.LayoutParams(-1, -2));

        splashMsg = new TextView(this);
        splashMsg.setTextColor(Color.parseColor("#FF6B78"));
        splashMsg.setTextSize(16);
        splashMsg.setGravity(Gravity.CENTER);
        splashMsg.setVisibility(View.GONE);
        splashMsg.setPadding(0, dp(14), 0, 0);
        l.addView(splashMsg, new LinearLayout.LayoutParams(-1, -2));
        splashBar = new android.widget.ProgressBar(this);
        splashBar.getIndeterminateDrawable().setColorFilter(Color.parseColor("#E11D2E"), android.graphics.PorterDuff.Mode.SRC_IN);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(36), dp(36));
        bp.topMargin = dp(28);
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
            splashMsg.setVisibility(View.GONE);
            splashBtn.setVisibility(View.GONE);
            splashBar.setVisibility(View.VISIBLE);
            startAt = android.os.SystemClock.uptimeMillis();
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
        if (web != null) web.evaluateJavascript("if(window.__komaStopRecording)window.__komaStopRecording()", null);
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
