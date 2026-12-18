package br.app.portaria.acesso;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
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
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.json.JSONArray;
import org.json.JSONObject;
import com.google.mediapipe.tasks.genai.llminference.LlmInference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.os.Handler;
import android.os.Looper;
import java.util.Locale;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;

public class MainActivity extends Activity {
    static final String HOST = "appassets.androidplatform.net";
    static final int PICK = 7;
    static final int MIC_REQ = 77;
    SpeechRecognizer recog;
    TextToSpeech tts;
    boolean ttsReady;
    String ttsPending;
    boolean listening;
    LlmInference llm;
    final ExecutorService agentEx = Executors.newSingleThreadExecutor();
    boolean alwaysOn;
    boolean front = true;
    boolean ttsBusy;
    final Handler h = new Handler(Looper.getMainLooper());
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

    static File folder() {
        return new File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "Portaria");
    }

    boolean canFiles() {
        try {
            if (Build.VERSION.SDK_INT >= 30) return android.os.Environment.isExternalStorageManager();
            if (Build.VERSION.SDK_INT >= 23) return checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    boolean lastCan;

    void folderChanged() {
        boolean c = canFiles();
        if (c == lastCan || web == null) return;
        lastCan = c;
        web.evaluateJavascript("window.__folder&&window.__folder(" + c + ")", null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        folderChanged();
        front = true;
        if (alwaysOn) scheduleListen(300);
    }

    @Override
    protected void onPause() {
        front = false;
        stopVoice();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (recog != null) { recog.destroy(); recog = null; }
        if (tts != null) { tts.shutdown(); tts = null; }
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == MIC_REQ) {
            boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
            voiceState(ok ? "perm" : "noperm");
            if (ok && alwaysOn) scheduleListen(0);
            if (!ok) alwaysOn = false;
        }
        folderChanged();
    }

    /* Comandos por voz: segurar o botão grava (startListening); soltar pede o resultado (stopListening) */
    void voiceState(String s) {
        if (web != null) web.evaluateJavascript("window.__voiceState&&window.__voiceState('" + s + "')", null);
    }

    boolean micGranted() {
        return checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    void voiceEnable() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { voiceState("nodev"); return; }
        if (!micGranted()) requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, MIC_REQ);
        else voiceState("perm");
    }

    void voiceStartListen() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { voiceState("nodev"); return; }
        if (!micGranted()) { voiceState("noperm"); return; }
        if (listening) return;
        if (recog == null) {
            recog = SpeechRecognizer.createSpeechRecognizer(this);
            recog.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle b) { }
                public void onBeginningOfSpeech() { }
                public void onRmsChanged(float f) { }
                public void onBufferReceived(byte[] b) { }
                public void onEndOfSpeech() { }
                public void onPartialResults(Bundle b) { }
                public void onEvent(int t, Bundle b) { }
                public void onResults(Bundle b) {
                    listening = false;
                    ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (r != null && !r.isEmpty() && web != null) {
                        web.evaluateJavascript("window.__voice&&window.__voice(" + JSONObject.quote(r.get(0)) + ")", null);
                    } else if (!alwaysOn) voiceState("none");
                    if (alwaysOn) scheduleListen(200);
                }
                public void onError(int e) {
                    listening = false;
                    if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { alwaysOn = false; voiceState("noperm"); return; }
                    if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && recog != null) { recog.destroy(); recog = null; }
                    if (alwaysOn) { scheduleListen(e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ? 150 : 800); return; }
                    voiceState("none");
                }
            });
        }
        Intent in = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        in.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        in.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        in.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        in.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        listening = true;
        recog.startListening(in);
    }

    /* Resposta em voz alta (português) para os comandos */
    void speakNow(final String text) {
        if (tts == null) {
            ttsPending = text;
            tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
                public void onInit(int st) {
                    if (st == TextToSpeech.SUCCESS) {
                        tts.setLanguage(new Locale("pt", "BR"));
                        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                            public void onStart(String id) { }
                            public void onDone(String id) { speakFinished(); }
                            public void onError(String id) { speakFinished(); }
                        });
                        ttsReady = true;
                        if (ttsPending != null) { doSpeak(ttsPending); ttsPending = null; }
                    }
                }
            });
            return;
        }
        if (ttsReady) doSpeak(text);
        else ttsPending = text;
    }

    void doSpeak(String text) {
        if (alwaysOn) { ttsBusy = true; stopVoice(); }
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "r") == TextToSpeech.ERROR) speakFinished();
    }

    void speakFinished() {
        ttsBusy = false;
        if (alwaysOn) scheduleListen(400);
    }

    /* Escutar sem botão: fica ouvindo sozinho (pausa enquanto o app fala e quando está em segundo plano) */
    void setAlways(boolean on) {
        alwaysOn = on;
        if (!on) { stopVoice(); return; }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { alwaysOn = false; voiceState("nodev"); return; }
        if (!micGranted()) { requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, MIC_REQ); return; }
        scheduleListen(0);
    }

    void scheduleListen(long ms) {
        h.postDelayed(new Runnable() {
            public void run() {
                if (alwaysOn && front && !listening && !ttsBusy) voiceStartListen();
            }
        }, ms);
    }

    void stopVoice() {
        if (recog != null && listening) recog.stopListening();
        listening = false;
    }

    static long sizeOf(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long n = 0;
        File[] l = f.listFiles();
        if (l != null) for (File x : l) n += sizeOf(x);
        return n;
    }

    static void listInto(File dir, String pre, JSONArray a) {
        File[] l = dir.listFiles();
        if (l == null) return;
        for (File x : l) {
            if (x.isDirectory()) { listInto(x, pre + x.getName() + "/", a); continue; }
            JSONArray r = new JSONArray();
            r.put(pre + x.getName());
            r.put(x.length());
            r.put(x.lastModified());
            a.put(r);
        }
    }

    static String safeName(String n) {
        String s = n == null ? "" : n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("\\s+", " ").trim();
        if (s.startsWith(".")) s = "_" + s;
        if (s.length() > 120) s = s.substring(0, 120);
        return s.isEmpty() ? "arquivo" : s;
    }

    static final String LOCAL = "portaria-local.json", LEGACY = "portaria-data.json", CLOUD = "portaria-cloud.json";

    boolean freshInstall() {
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.firstInstallTime == pi.lastUpdateTime;
        } catch (Exception e) {
            return false;
        }
    }

    boolean writeAtomic(String name, String json) {
        try {
            File dir = getFilesDir();
            File tmp = new File(dir, name + ".tmp");
            File dst = new File(dir, name);
            FileOutputStream o = new FileOutputStream(tmp);
            o.write(json.getBytes("UTF-8"));
            o.getFD().sync();
            o.close();
            if (!tmp.renameTo(dst)) {
                dst.delete();
                if (!tmp.renameTo(dst)) return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static String readText(File f) {
        try {
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            in.close();
            return b.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    class Bridge {
        /* JS: liga/desliga o comando por voz (pede a permissão do microfone ao ligar) */
        @JavascriptInterface
        public void voice(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() { if (on) voiceEnable(); else stopVoice(); }
            });
        }

        /* JS: liga/desliga escutar sem apertar o botão */
        @JavascriptInterface
        public void voiceAlways(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() { setAlways(on); }
            });
        }

        /* JS: pergunta ao modelo que roda no celular (Downloads/Portaria/agente.task); responde em __agentReply */
        @JavascriptInterface
        public void agentAsk(final String id, final String prompt) {
            agentEx.execute(new Runnable() {
                public void run() {
                    String reply;
                    try {
                        File m = new File(folder(), "agente.task");
                        if (!m.exists()) {
                            reply = "Arquivo do modelo não encontrado: Downloads/Portaria/agente.task";
                        } else {
                            synchronized (MainActivity.this) {
                                if (llm == null) {
                                    LlmInference.LlmInferenceOptions o = LlmInference.LlmInferenceOptions.builder()
                                            .setModelPath(m.getAbsolutePath()).setMaxTokens(512).build();
                                    llm = LlmInference.createFromOptions(MainActivity.this, o);
                                }
                                reply = llm.generateResponse(prompt);
                            }
                        }
                    } catch (Throwable e) {
                        reply = "Erro ao usar o modelo: " + e;
                    }
                    final String out = reply;
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (web != null) web.evaluateJavascript("window.__agentReply&&window.__agentReply(" + JSONObject.quote(id) + "," + JSONObject.quote(out) + ")", null);
                        }
                    });
                }
            });
        }

        /* JS: fala a resposta do comando */
        @JavascriptInterface
        public void speak(final String text) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() { speakNow(text); }
            });
        }

        /* JS: começa a gravar ao segurar o botão */
        @JavascriptInterface
        public void voiceStart() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() { voiceStartListen(); }
            });
        }

        /* JS: termina a gravação ao soltar o botão; o resultado volta por window.__voice */
        @JavascriptInterface
        public void voiceStop() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() { stopVoice(); }
            });
        }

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
                boolean ok = writeAtomic(LOCAL, json);
                if (ok) try { new File(getFilesDir(), LEGACY).delete(); } catch (Exception e) { }
                return ok;
            }
        }

        /* Dados do app: portaria-local.json nunca vai para o Google.
           portaria-data.json era o arquivo antigo, que ia para o backup do Google:
           numa atualização ele é aproveitado; numa instalação nova ele só pode ter
           vindo do Google, então é descartado (o backup do Google é desligado por padrão). */
        @JavascriptInterface
        public String load() {
            synchronized (MainActivity.class) {
                File f = new File(getFilesDir(), LOCAL);
                if (f.exists()) return readText(f);
                File old = new File(getFilesDir(), LEGACY);
                if (!old.exists()) return "";
                if (freshInstall()) { old.delete(); return ""; }
                String t = readText(old);
                if (t.length() > 0 && writeAtomic(LOCAL, t)) old.delete();
                return t;
            }
        }

        /* Cópia para o backup do Google: só existe quando a opção está ligada no app */
        @JavascriptInterface
        public boolean cloudPut(String json) {
            synchronized (MainActivity.class) {
                boolean ok = writeAtomic(CLOUD, json);
                if (ok) try { new android.app.backup.BackupManager(MainActivity.this).dataChanged(); } catch (Exception e) { }
                return ok;
            }
        }

        @JavascriptInterface
        public void cloudDel() {
            synchronized (MainActivity.class) {
                File f = new File(getFilesDir(), CLOUD);
                if (f.exists() && f.delete()) try { new android.app.backup.BackupManager(MainActivity.this).dataChanged(); } catch (Exception e) { }
            }
        }

        @JavascriptInterface
        public String cloudGet() {
            synchronized (MainActivity.class) {
                File f = new File(getFilesDir(), CLOUD);
                return f.exists() ? readText(f) : "";
            }
        }

        @JavascriptInterface
        public boolean folderOk() {
            lastCan = canFiles();
            if (lastCan) try { File d = folder(); if (!d.isDirectory()) d.mkdirs(); } catch (Exception e) { }
            return lastCan;
        }

        @JavascriptInterface
        public void askFolder() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (Build.VERSION.SDK_INT >= 30) {
                            try {
                                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
                            } catch (Exception e) {
                                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                            }
                        } else if (Build.VERSION.SDK_INT >= 23) {
                            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE, android.Manifest.permission.READ_EXTERNAL_STORAGE}, 9);
                        }
                    } catch (Exception e) { }
                }
            });
        }

        @JavascriptInterface
        public String readFolder(String name) {
            if (!canFiles()) return "";
            try {
                File f = new File(folder(), safeName(name));
                String nm = f.getName();
                int dot = nm.lastIndexOf('.');
                String base = dot > 0 ? nm.substring(0, dot) : nm;
                File[] l = folder().listFiles();
                if (l != null) for (File x : l)
                    if (x.isFile() && x.getName().startsWith(base) && x.getName().endsWith(".json") && (!f.isFile() || x.lastModified() > f.lastModified())) f = x;
                if (!f.isFile()) return "";
                java.io.FileInputStream in = new java.io.FileInputStream(f);
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                in.close();
                return b.toString("UTF-8");
            } catch (Throwable e) {
                return "";
            }
        }

        @JavascriptInterface
        public String folderInfo() {
            try {
                org.json.JSONObject o = new org.json.JSONObject();
                JSONArray a = new JSONArray();
                boolean ok = canFiles();
                o.put("ok", ok);
                if (ok) {
                    File d = folder();
                    if (d.isDirectory()) listInto(d, "", a);
                } else if (Build.VERSION.SDK_INT >= 29) {
                    android.database.Cursor c = null;
                    try {
                        c = getContentResolver().query(downloads(), new String[]{"_display_name", "_size", "date_modified"}, "relative_path LIKE ?", new String[]{"Download/Portaria%"}, null);
                        while (c != null && c.moveToNext()) {
                            JSONArray r = new JSONArray();
                            r.put(c.getString(0));
                            r.put(c.getLong(1));
                            r.put(c.getLong(2) * 1000L);
                            a.put(r);
                        }
                    } catch (Exception e) {
                    } finally {
                        if (c != null) c.close();
                    }
                }
                o.put("files", a);
                long app = 0;
                try {
                    app = sizeOf(getFilesDir().getParentFile()) + sizeOf(getCacheDir());
                } catch (Exception e) { }
                o.put("app", app);
                try {
                    android.os.StatFs st = new android.os.StatFs(android.os.Environment.getExternalStorageDirectory().getPath());
                    o.put("free", st.getAvailableBytes());
                    o.put("total", st.getTotalBytes());
                } catch (Exception e) { }
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public int delFolder(String namesJson) {
            int n = 0;
            try {
                JSONArray a = new JSONArray(namesJson);
                File d = folder();
                for (int i = 0; i < a.length(); i++) {
                    String nm = a.getString(i);
                    if (nm.contains("..")) continue;
                    boolean done = false;
                    if (canFiles()) {
                        File f = new File(d, nm);
                        if (f.isFile() && f.delete()) { n++; done = true; scan(f); }
                    }
                    if (!done && Build.VERSION.SDK_INT >= 29) {
                        Uri u = findOwn(getContentResolver(), new File(nm).getName());
                        if (u != null) try { n += getContentResolver().delete(u, null, null); } catch (Exception e) { }
                    }
                }
            } catch (Exception e) { }
            return n;
        }

        void scan(File f) {
            try { android.media.MediaScannerConnection.scanFile(MainActivity.this, new String[]{f.getAbsolutePath()}, null, null); } catch (Exception e) { }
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
            if (canFiles()) {
                try {
                    byte[] d = Base64.decode(b64, Base64.DEFAULT);
                    File dir = folder();
                    if (!dir.isDirectory()) dir.mkdirs();
                    File f = new File(dir, safeName(name));
                    File tmp = new File(dir, "." + f.getName() + ".tmp");
                    FileOutputStream o = new FileOutputStream(tmp);
                    o.write(d);
                    o.getFD().sync();
                    o.close();
                    if (!tmp.renameTo(f)) {
                        f.delete();
                        if (!tmp.renameTo(f)) { tmp.delete(); throw new IOException("rename"); }
                    }
                    scan(f);
                    return "ok:Downloads/Portaria";
                } catch (Throwable e) { }
            }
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
        public String ocr(String b64) {
            try {
                byte[] d = Base64.decode(b64, Base64.DEFAULT);
                Bitmap bm = BitmapFactory.decodeByteArray(d, 0, d.length);
                if (bm == null) return "ERR:imagem";
                TextRecognizer r = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                Text t = Tasks.await(r.process(InputImage.fromBitmap(bm, 0)));
                JSONArray a = new JSONArray();
                for (Text.TextBlock bl : t.getTextBlocks())
                    for (Text.Line ln : bl.getLines()) {
                        JSONArray x = new JSONArray();
                        x.put(ln.getText());
                        android.graphics.Rect bx = ln.getBoundingBox();
                        x.put(bx == null ? 0 : bx.top);
                        x.put(bx == null ? 0 : bx.left);
                        a.put(x);
                    }
                r.close();
                return a.toString();
            } catch (Throwable e) {
                return "ERR:" + e.getMessage();
            }
        }

        @JavascriptInterface
        public int wipeFiles() {
            int n = 0;
            cloudDel();
            try {
                File dir = new File(getCacheDir(), "share");
                File[] old = dir.listFiles();
                if (old != null) for (File x : old) x.delete();
            } catch (Exception e) { }
            if (canFiles()) {
                File[] l = folder().listFiles();
                if (l != null) for (File x : l) if (x.isFile() && x.delete()) { n++; scan(x); }
            }
            if (Build.VERSION.SDK_INT < 29) return n;
            try {
                n += getContentResolver().delete(downloads(), "relative_path LIKE ?", new String[]{"Download/Portaria%"});
            } catch (Exception e) { }
            return n;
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
        public void view(String name, final String type, String b64) {
            try {
                byte[] d = Base64.decode(b64, Base64.DEFAULT);
                File dir = new File(getCacheDir(), "share");
                dir.mkdirs();
                final File f = new File(dir, safeName(name));
                FileOutputStream o = new FileOutputStream(f);
                o.write(d);
                o.close();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Uri u = Uri.parse("content://br.app.portaria.acesso.files/" + Uri.encode(f.getName()));
                        Intent i = new Intent(Intent.ACTION_VIEW);
                        i.setDataAndType(u, type);
                        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try {
                            startActivity(i);
                        } catch (Exception e) {
                            Intent c = Intent.createChooser(i, "Abrir " + f.getName());
                            c.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            try { startActivity(c); } catch (Exception e2) { }
                        }
                    }
                });
            } catch (Exception e) { }
        }

        @JavascriptInterface
        public void shareWa(String name, final String type, String b64) {
            try {
                byte[] d = Base64.decode(b64, Base64.DEFAULT);
                File dir = new File(getCacheDir(), "share");
                dir.mkdirs();
                final File f = new File(dir, safeName(name));
                FileOutputStream o = new FileOutputStream(f);
                o.write(d);
                o.close();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Uri u = Uri.parse("content://br.app.portaria.acesso.files/" + Uri.encode(f.getName()));
                        String[] pk = {"com.whatsapp", "com.whatsapp.w4b"};
                        for (String p : pk) {
                            Intent i = new Intent(Intent.ACTION_SEND);
                            i.setType(type);
                            i.setPackage(p);
                            i.putExtra(Intent.EXTRA_STREAM, u);
                            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            try { startActivity(i); return; } catch (Exception e) { }
                        }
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
