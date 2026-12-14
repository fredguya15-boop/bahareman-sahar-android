package com.bahareman.sahar;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.io.FileOutputStream;

/** Thin shell: opens the live Sahar web app and gives it a native reminder bridge (BhNative). */
public class MainActivity extends Activity {

    static final String HOME = "https://bahareman.com/saharkhiz/?src=apk";
    private static final int REQ_NOTIF = 11;
    private static final int REQ_FILE = 12;

    private WebView web;
    /** Host of the page now shown; the native bridge answers only on bahareman.com. */
    volatile String pageHost = "bahareman.com";
    private ValueCallback<Uri[]> filePicker;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUserAgentString(s.getUserAgentString() + " BaharemanSahar/" + versionName());

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.addJavascriptInterface(new Bridge(this), "BhNative");
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        web.setDownloadListener((url, ua, cd, mime, len) -> openExternal(Uri.parse(url)));

        web.loadUrl(launchUrl(getIntent()));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.hasExtra("url")) {
            web.loadUrl(launchUrl(intent));
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
        }
        super.onDestroy();
    }

    String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.0";
        }
    }

    boolean notifGranted() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    void ensureNotifPermission() {
        if (!notifGranted()) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    private String launchUrl(Intent i) {
        String u = i == null ? null : i.getStringExtra("url");
        if (u != null && u.startsWith("https://bahareman.com/")) {
            return u;
        }
        return HOME;
    }

    private static boolean inside(String host) {
        return host.equals("bahareman.com") || host.endsWith(".bahareman.com")
                || host.endsWith("zarinpal.com") || host.endsWith("shaparak.ir")
                || host.endsWith("snapppay.ir") || host.endsWith("torobpay.com");
    }

    private void openExternal(Uri u) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }

    private void showOffline() {
        String html = "<!doctype html><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<body style=\"margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;"
                + "background:#101a33;color:#fff;font-family:sans-serif;text-align:center;direction:rtl\">"
                + "<div style='padding:24px'><h2>اینترنت وصل نیست</h2>"
                + "<p>اتصال را بررسی کن و دوباره امتحان کن.</p>"
                + "<a href='" + HOME + "' style='display:inline-block;margin-top:12px;padding:12px 28px;"
                + "border-radius:12px;background:#f5b942;color:#101a33;text-decoration:none;font-weight:bold'>"
                + "تلاش دوباره</a></div></body>";
        web.loadDataWithBaseURL(HOME, html, "text/html", "UTF-8", null);
    }

    boolean trusted() {
        String h = pageHost == null ? "" : pageHost;
        return h.equals("bahareman.com") || h.endsWith(".bahareman.com");
    }

    /** Wake-up alarms need «Alarms & reminders» on Android 12+; ask once, only when an alarm is set. */
    void ensureExactAlarm() {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }
        android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null || am.canScheduleExactAlarms()) {
            return;
        }
        android.content.SharedPreferences sp = getSharedPreferences("bsh", MODE_PRIVATE);
        if (sp.getBoolean("exact_asked", false)) {
            return;
        }
        sp.edit().putBoolean("exact_asked", true).apply();
        new android.app.AlertDialog.Builder(this)
                .setTitle("زنگ دقیق بیداری")
                .setMessage("برای اینکه زنگ سحرخیزی سر ساعت به صدا درآید، در صفحهٔ بعد گزینهٔ «زنگ‌ها و یادآورها» را برای این اپ روشن کن.")
                .setPositiveButton("باشه", (d, w) -> {
                    try {
                        startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {
                    }
                })
                .setNegativeButton("بعداً", null)
                .show();
    }

    private class Client extends WebViewClient {
        @Override
        public void onPageStarted(WebView v, String url, Bitmap icon) {
            try {
                Uri u = Uri.parse(url);
                pageHost = u.getHost() == null ? "" : u.getHost().toLowerCase();
            } catch (Exception e) {
                pageHost = "";
            }
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String scheme = u.getScheme() == null ? "" : u.getScheme();
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase();
            if (scheme.equals("https") || scheme.equals("http")) {
                if (inside(host)) {
                    return false;
                }
                openExternal(u);
                return true;
            }
            if (scheme.equals("about") || scheme.equals("data") || scheme.equals("blob")) {
                return false;
            }
            openExternal(u);
            return true;
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) {
                showOffline();
            }
        }
    }

    private class Chrome extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
            if (filePicker != null) {
                filePicker.onReceiveValue(null);
            }
            filePicker = cb;
            try {
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                Intent chooser = Intent.createChooser(pick, "انتخاب تصویر");
                chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{new Intent(MediaStore.ACTION_IMAGE_CAPTURE)});
                startActivityForResult(chooser, REQ_FILE);
            } catch (Exception e) {
                filePicker.onReceiveValue(null);
                filePicker = null;
                return false;
            }
            return true;
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req != REQ_FILE) {
            super.onActivityResult(req, res, data);
            return;
        }
        Uri[] out = null;
        if (res == RESULT_OK && data != null) {
            if (data.getData() != null) {
                out = new Uri[]{data.getData()};
            } else if (data.getExtras() != null && data.getExtras().get("data") instanceof Bitmap) {
                try {
                    File f = new File(getCacheDir(), "sahar-" + System.currentTimeMillis() + ".jpg");
                    FileOutputStream o = new FileOutputStream(f);
                    ((Bitmap) data.getExtras().get("data")).compress(Bitmap.CompressFormat.JPEG, 90, o);
                    o.close();
                    out = new Uri[]{Uri.fromFile(f)};
                } catch (Exception e) {
                    out = null;
                }
            }
        }
        if (filePicker != null) {
            filePicker.onReceiveValue(out);
            filePicker = null;
        }
    }
}
