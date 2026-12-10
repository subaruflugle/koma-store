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
        s.setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setBackgroundColor(Color.parseColor("#0A0608"));

        web.setWebViewClient(new WebViewClient() {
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

        updateView = buildUpdateView();
        updateView.setVisibility(View.GONE);
        root.addView(updateView, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        String go = getIntent().getStringExtra("url");
        if (b != null) web.restoreState(b); else web.loadUrl(go != null && go.startsWith(SITE) ? go : SITE);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9);
        }
        JobScheduler js = (JobScheduler) getSystemService(JOB_SCHEDULER_SERVICE);
        if (js != null && js.getPendingJob(1) == null) {
            js.schedule(new JobInfo.Builder(1, new ComponentName(this, NotifyJob.class))
                    .setPeriodic(15 * 60 * 1000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true).build());
        }
    }

    View buildUpdateView() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(Color.parseColor("#0A0608"));
        l.setPadding(60, 60, 60, 60);
        l.setClickable(true);
        TextView t = new TextView(this);
        t.setText("تحديث مطلوب");
        t.setTextColor(Color.WHITE);
        t.setTextSize(26);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        TextView m = new TextView(this);
        m.setText("يوجد إصدار جديد من Koma Store. لازم تحدّث التطبيق من موقعنا الرسمي عشان تكمل الاستخدام.");
        m.setTextColor(Color.parseColor("#C9B8BC"));
        m.setTextSize(16);
        m.setGravity(Gravity.CENTER);
        m.setPadding(0, 30, 0, 50);
        Button bt = new Button(this);
        bt.setText("تحديث من الموقع الرسمي");
        bt.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(UPDATE_PAGE)));
            } catch (ActivityNotFoundException ignored) { }
        });
        l.addView(t, new LinearLayout.LayoutParams(-1, -2));
        l.addView(m, new LinearLayout.LayoutParams(-1, -2));
        l.addView(bt, new LinearLayout.LayoutParams(-2, -2));
        return l;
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
                    updateView.setVisibility(need ? View.VISIBLE : View.GONE);
                });
            } catch (Exception ignored) { }
        }).start();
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
