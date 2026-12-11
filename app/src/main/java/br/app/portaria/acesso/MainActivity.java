package br.app.portaria.acesso;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import org.json.JSONObject;
import android.util.Base64;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;

public class MainActivity extends Activity {
    static final String HOST = "appassets.androidplatform.net";
    static final int PICK = 7;
    WebView web;
    ValueCallback<Uri[]> fileCb;
    Uri camUri;
    File camFile;

    static String mime(String p) {
        String e = p.substring(p.lastIndexOf('.') + 1).toLowerCase();
        if (e.equals("html")) return "text/html";
        if (e.equals("js")) return "application/javascript";
        if (e.equals("css")) return "text/css";
        if (e.equals("png")) return "image/png";
        if (e.equals("woff2")) return "font/woff2";
        if (e.equals("json") || e.equals("webmanifest")) return "application/json";
        return "application/octet-stream";
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        applyBars(isNight());
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        web.addJavascriptInterface(new Bridge(), "AndroidApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String p = u.getPath();
                if (p == null || p.equals("/") || p.isEmpty()) p = "/index.html";
                if (p.contains("..")) return notFound();
                try {
                    InputStream in = getAssets().open("www" + p);
                    String m = mime(p);
                    WebResourceResponse res = new WebResourceResponse(m, m.startsWith("text") || m.contains("javascript") || m.contains("json") ? "utf-8" : null, in);
                    HashMap<String, String> h = new HashMap<String, String>();
                    h.put("Cache-Control", "no-cache");
                    h.put("Access-Control-Allow-Origin", "*");
                    res.setResponseHeaders(h);
                    return res;
                } catch (IOException e) {
                    return notFound();
                }
            }

            WebResourceResponse notFound() {
                return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<String, String>(), null);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                Uri u = Uri.parse(url);
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                boolean img = false;
                String[] at = params != null ? params.getAcceptTypes() : null;
                if (at != null) for (String a : at) if (a != null && a.startsWith("image")) img = true;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(img ? "image/*" : "*/*");
                Intent ch = Intent.createChooser(i, img ? "Adicionar foto" : "Escolher arquivo de backup");
                camUri = null;
                camFile = null;
                Intent camI = null;
                if (img) {
                    try {
                        File dir = new File(getCacheDir(), "share");
                        if (!dir.exists()) dir.mkdirs();
                        File[] old = dir.listFiles();
                        if (old != null) for (File o : old) if (o.getName().startsWith("cam_")) o.delete();
                        File f = new File(dir, "cam_" + System.currentTimeMillis() + ".jpg");
                        f.createNewFile();
                        Uri u = Uri.parse("content://br.app.portaria.acesso.files/" + f.getName());
                        Intent c = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        c.putExtra(MediaStore.EXTRA_OUTPUT, u);
                        c.setClipData(ClipData.newRawUri("", u));
                        c.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        ch.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{c});
                        camI = c;
                        camUri = u;
                        camFile = f;
                    } catch (Exception e) {
                        camUri = null;
                        camFile = null;
                    }
                }
                boolean direct = camI != null && params != null && params.isCaptureEnabled();
                try {
                    startActivityForResult(direct ? camI : ch, PICK);
                } catch (Exception e) {
                    try {
                        startActivityForResult(ch, PICK);
                    } catch (Exception e2) {
                        fileCb = null;
                        return false;
                    }
                }
                return true;
            }
        });
        if (state != null) web.restoreState(state);
        if (web.getUrl() == null) web.loadUrl("https://" + HOST + "/index.html");
    }

    boolean isNight() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    void applyBars(boolean dark) {
        int surface = Color.parseColor(dark ? "#10142A" : "#DCE2FD");
        int navBar = Color.parseColor(dark ? "#0A0C16" : "#EEF0FA");
        if (web != null) web.setBackgroundColor(surface);
        if (Build.VERSION.SDK_INT >= 23) {
            int f = dark ? 0 : 0x2000;
            getWindow().setStatusBarColor(surface);
            if (Build.VERSION.SDK_INT >= 27) {
                if (!dark) f |= 0x10;
                getWindow().setNavigationBarColor(navBar);
            } else {
                getWindow().setNavigationBarColor(Color.parseColor("#0B0E17"));
            }
            getWindow().getDecorView().setSystemUiVisibility(f);
        } else {
            getWindow().setStatusBarColor(Color.parseColor("#2549ED"));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        WaAuto.resumed();
        if (web != null) web.evaluateJavascript("window.__waAutoDraw&&window.__waAutoDraw()", null);
    }

    void js(final String code) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (web != null) web.evaluateJavascript(code, null);
            }
        });
    }

    final WaAuto.Cb waCb = new WaAuto.Cb() {
        @Override
        public void done(boolean ok) {
            js("window.__waDone&&window.__waDone(" + (ok ? 1 : 0) + ")");
        }

        @Override
        public void learned(String name) {
            js("window.__waLearn&&window.__waLearn(" + JSONObject.quote(name) + ")");
        }
    };

    boolean autoOn() {
        try {
            String v = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return v != null && v.contains(getPackageName() + "/") && v.contains("WaAuto");
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (web != null) web.evaluateJavascript("window.__sysTheme&&window.__sysTheme()", null);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == PICK && fileCb != null) {
            Uri[] r = null;
            if (res == RESULT_OK && data != null && data.getData() != null) r = new Uri[]{data.getData()};
            else if (res == RESULT_OK && camUri != null && camFile != null && camFile.length() > 0) r = new Uri[]{camUri};
            camUri = null;
            camFile = null;
            fileCb.onReceiveValue(r);
            fileCb = null;
            return;
        }
        super.onActivityResult(req, res, data);
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(window.__back&&window.__back())?1:0", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String v) {
                if ("1".equals(v)) return;
                if (web.canGoBack()) web.goBack(); else finish();
            }
        });
    }

    static String safeName(String n) {
        String s = n == null ? "" : n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("\\s+", " ").trim();
        if (s.startsWith(".")) s = "_" + s;
        if (s.length() > 120) s = s.substring(0, 120);
        return s.isEmpty() ? "arquivo" : s;
    }

    class Bridge {
        @JavascriptInterface
        public boolean sysDark() {
            return isNight();
        }

        @JavascriptInterface
        public void status(final String color, final boolean lightIcons) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        getWindow().setStatusBarColor(Color.parseColor(color));
                        if (Build.VERSION.SDK_INT >= 30) {
                            android.view.WindowInsetsController wc = getWindow().getInsetsController();
                            if (wc != null) wc.setSystemBarsAppearance(lightIcons ? 0 : android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                                    android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
                        } else if (Build.VERSION.SDK_INT >= 23) {
                            View d = getWindow().getDecorView();
                            int f = d.getSystemUiVisibility();
                            f = lightIcons ? (f & ~0x2000) : (f | 0x2000);
                            d.setSystemUiVisibility(f);
                        }
                    } catch (Exception e) { }
                }
            });
        }

        @JavascriptInterface
        public void bars(final boolean dark) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() { applyBars(dark); }
            });
        }

        @JavascriptInterface
        public boolean store(String json) {
            synchronized (MainActivity.class) {
                try {
                    File dir = getFilesDir();
                    File tmp = new File(dir, "portaria-data.tmp");
                    File dst = new File(dir, "portaria-data.json");
                    FileOutputStream o = new FileOutputStream(tmp);
                    o.write(json.getBytes("UTF-8"));
                    o.getFD().sync();
                    o.close();
                    if (!tmp.renameTo(dst)) {
                        dst.delete();
                        if (!tmp.renameTo(dst)) return false;
                    }
                    try { new android.app.backup.BackupManager(MainActivity.this).dataChanged(); } catch (Exception e) { }
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
        }

        @JavascriptInterface
        public String load() {
            synchronized (MainActivity.class) {
                try {
                    File f = new File(getFilesDir(), "portaria-data.json");
                    if (!f.exists()) return "";
                    java.io.FileInputStream in = new java.io.FileInputStream(f);
                    java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                    in.close();
                    return b.toString("UTF-8");
                } catch (Exception e) {
                    return "";
                }
            }
        }

        Uri downloads() { return Uri.parse("content://media/external/downloads"); }

        Uri findOwn(ContentResolver cr, String name) {
            android.database.Cursor c = null;
            try {
                c = cr.query(downloads(), new String[]{"_id"}, "_display_name=? AND relative_path LIKE ?",
                        new String[]{name, "Download/Portaria%"}, null);
                if (c != null && c.moveToFirst()) return android.content.ContentUris.withAppendedId(downloads(), c.getLong(0));
            } catch (Exception e) {
            } finally {
                if (c != null) c.close();
            }
            return null;
        }

        @JavascriptInterface
        public String save(String name, String type, String b64) {
            if (Build.VERSION.SDK_INT < 29) return "no";
            try {
                byte[] d = Base64.decode(b64, Base64.DEFAULT);
                ContentResolver cr = getContentResolver();
                String n = safeName(name);
                Uri u = findOwn(cr, n);
                if (u == null) {
                    ContentValues cv = new ContentValues();
                    cv.put("_display_name", n);
                    cv.put("mime_type", type);
                    cv.put("relative_path", "Download/Portaria");
                    u = cr.insert(downloads(), cv);
                }
                if (u == null) return "no";
                OutputStream o = cr.openOutputStream(u, "wt");
                o.write(d);
                o.close();
                return "ok:Downloads/Portaria";
            } catch (Exception e) {
                return "no";
            }
        }

        @JavascriptInterface
        public int cleanBackups() {
            if (Build.VERSION.SDK_INT < 29) return 0;
            try {
                return getContentResolver().delete(downloads(), "_display_name LIKE ? AND relative_path LIKE ?",
                        new String[]{"NAS-Portaria-backup-%", "Download/Portaria%"});
            } catch (Exception e) {
                return 0;
            }
        }

        @JavascriptInterface
        public boolean waAuto() {
            return autoOn();
        }

        @JavascriptInterface
        public String waDiag() {
            String d = WaAuto.diag;
            if (!autoOn()) d = "o envio automático está desligado no Android";
            else if (WaAuto.self == null) d = "o Android ainda não ligou o serviço. Desligue e ligue o envio automático de novo";
            return d == null ? "" : d;
        }

        @JavascriptInterface
        public void waAutoSetup() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                    } catch (Exception e) { }
                }
            });
        }

        @JavascriptInterface
        public void waLink(final String link, final String pkg) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (autoOn()) WaAuto.learn(pkg, waCb);
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    if (pkg != null && pkg.length() > 0) {
                        Intent w = new Intent(i);
                        w.setPackage(pkg);
                        try { startActivity(w); return; } catch (Exception e) { }
                    }
                    try { startActivity(i); } catch (Exception e) { }
                }
            });
        }

        @JavascriptInterface
        public boolean shareWaTo(String name, String b64, String text, String pkg, String group) {
            boolean auto = group != null && group.trim().length() > 0 && autoOn();
            if (auto) WaAuto.start(group.trim(), pkg, waCb);
            shareWa(name, b64, text, pkg);
            return auto;
        }

        @JavascriptInterface
        public void shareWa(String name, String b64, final String text, final String pkg) {
            try {
                Uri img = null;
                if (b64 != null && b64.length() > 0) {
                    byte[] d = Base64.decode(b64, Base64.DEFAULT);
                    File dir = new File(getCacheDir(), "share");
                    dir.mkdirs();
                    File[] old = dir.listFiles();
                    long lim = System.currentTimeMillis() - 3600000L;
                    if (old != null) for (File x : old) if (x.lastModified() < lim) x.delete();
                    File f = new File(dir, safeName(name));
                    FileOutputStream o = new FileOutputStream(f);
                    o.write(d);
                    o.close();
                    img = Uri.parse("content://br.app.portaria.acesso.files/" + Uri.encode(f.getName()));
                }
                final Uri u = img;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Intent i = new Intent(Intent.ACTION_SEND);
                        if (u != null) {
                            i.setType("image/jpeg");
                            i.putExtra(Intent.EXTRA_STREAM, u);
                            i.setClipData(ClipData.newRawUri("", u));
                            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        } else {
                            i.setType("text/plain");
                        }
                        if (text != null) i.putExtra(Intent.EXTRA_TEXT, text);
                        if (pkg != null && pkg.length() > 0) {
                            Intent w = new Intent(i);
                            w.setPackage(pkg);
                            try { startActivity(w); return; } catch (Exception e) { }
                        }
                        Intent c = Intent.createChooser(i, "Enviar no WhatsApp");
                        c.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try { startActivity(c); } catch (Exception e) { }
                    }
                });
            } catch (Exception e) { }
        }

        @JavascriptInterface
        public boolean hasApp(String pkg) {
            try {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.setPackage(pkg);
                return i.resolveActivity(getPackageManager()) != null;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void share(String name, final String type, String b64) {
            try {
                byte[] d = Base64.decode(b64, Base64.DEFAULT);
                File dir = new File(getCacheDir(), "share");
                dir.mkdirs();
                File[] old = dir.listFiles();
                long lim = System.currentTimeMillis() - 3600000L;
                if (old != null) for (File x : old) if (x.lastModified() < lim) x.delete();
                final File f = new File(dir, safeName(name));
                FileOutputStream o = new FileOutputStream(f);
                o.write(d);
                o.close();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Uri u = Uri.parse("content://br.app.portaria.acesso.files/" + Uri.encode(f.getName()));
                        Intent i = new Intent(Intent.ACTION_SEND);
                        i.setType(type);
                        i.putExtra(Intent.EXTRA_STREAM, u);
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        Intent c = Intent.createChooser(i, "Enviar " + f.getName());
                        c.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try { startActivity(c); } catch (Exception e) { }
                    }
                });
            } catch (Exception e) { }
        }
    }
}
