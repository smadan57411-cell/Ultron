package com.ultron.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.view.WindowManager;
import android.webkit.WebView;

import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class MainActivity extends Activity {
    private static final int VOICE = 1;
    private WebView web;
    private TextToSpeech tts;

    // hands-free: listens again and again, only while this screen is open
    private static final int MIC_PERMISSION = 2;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable listenAgain = this::listenNow;
    private SpeechRecognizer recognizer;
    private boolean handsFree;
    private boolean visible;
    private String language = "en-IN";

    private void listenNow() {
        if (!handsFree || !visible || recognizer == null) return;
        if (tts.isSpeaking()) {          // do not listen to our own voice
            later(500);
            return;
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language);
        recognizer.cancel();
        recognizer.startListening(i);
    }

    private void later(long millis) {
        handler.removeCallbacks(listenAgain);
        handler.postDelayed(listenAgain, millis);
    }

    private void setHandsFree(boolean on) {
        if (on && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
            return;
        }
        if (on && !SpeechRecognizer.isRecognitionAvailable(this)) {
            web.evaluateJavascript("show('Voice recognition is not available on this phone.')", null);
            return;
        }
        handsFree = on;
        handler.removeCallbacks(listenAgain);
        if (on) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this);
                recognizer.setRecognitionListener(new Listener());
            }
            later(200);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            if (recognizer != null) recognizer.cancel();
        }
        web.evaluateJavascript("handsState(" + on + ")", null);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (request != MIC_PERMISSION) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) setHandsFree(true);
        else web.evaluateJavascript("show('Microphone permission is needed for hands-free.')", null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        later(500);
    }

    @Override
    protected void onPause() {
        visible = false;
        handler.removeCallbacks(listenAgain);
        if (recognizer != null) recognizer.cancel();
        super.onPause();
    }

    class Listener implements RecognitionListener {
        @Override public void onResults(Bundle results) {
            ArrayList<String> words = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (handsFree && words != null && !words.isEmpty()) {
                web.evaluateJavascript("heard(" + JSONObject.quote(words.get(0)) + ")", null);
            }
            later(800);
        }
        @Override public void onError(int error) {
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) setHandsFree(false);
            else later(1000);
        }
        @Override public void onReadyForSpeech(Bundle params) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float level) { }
        @Override public void onBufferReceived(byte[] buffer) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onPartialResults(Bundle partial) { }
        @Override public void onEvent(int type, Bundle params) { }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Phone");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        tts = new TextToSpeech(this, status -> { });
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        tts.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != VOICE || result != RESULT_OK || data == null) return;
        ArrayList<String> words = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (words != null && !words.isEmpty()) {
            web.evaluateJavascript("send(" + JSONObject.quote(words.get(0)) + ",true)", null);
        }
    }

    private boolean start(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String simple(String s) {
        return s.toLowerCase().replaceAll("[\\s'\u2019]", "");
    }

    /** Methods the page can call. Only our own bundled page is ever loaded. */
    class Bridge {
        @JavascriptInterface
        public String load() {
            return getPreferences(MODE_PRIVATE).getString("data", "");
        }

        @JavascriptInterface
        public void save(String data) {
            getPreferences(MODE_PRIVATE).edit().putString("data", data).apply();
        }

        @JavascriptInterface
        public String openApp(String name) {
            String want = simple(name);
            switch (want) {
                case "settings": return start(new Intent(Settings.ACTION_SETTINGS)) ? "Settings" : "";
                case "wifi": return start(new Intent(Settings.ACTION_WIFI_SETTINGS)) ? "Wi-Fi" : "";
                case "bluetooth": return start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) ? "Bluetooth" : "";
                case "dialer": return start(new Intent(Intent.ACTION_DIAL)) ? "Dialer" : "";
                case "camera": return start(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) ? "Camera" : "";
                default: break;
            }
            if (want.isEmpty()) return "";
            PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
            ResolveInfo best = null;
            int bestScore = 0;
            for (ResolveInfo app : apps) {
                String label = simple(app.loadLabel(pm).toString());
                int score = label.equals(want) ? 3 : label.startsWith(want) ? 2
                        : want.length() > 3 && label.contains(want) ? 1 : 0;
                if (score > bestScore) {
                    best = app;
                    bestScore = score;
                }
            }
            if (best == null) return "";
            Intent launch = pm.getLaunchIntentForPackage(best.activityInfo.packageName);
            return launch != null && start(launch) ? best.loadLabel(pm).toString() : "";
        }

        @JavascriptInterface
        public boolean openUrl(String url) {
            if (!url.startsWith("https://") && !url.startsWith("tel:")) return false;
            String action = url.startsWith("tel:") ? Intent.ACTION_DIAL : Intent.ACTION_VIEW;
            return start(new Intent(action, Uri.parse(url)));
        }

        @JavascriptInterface
        public void listen(String language) {
            runOnUiThread(() -> {
                setHandsFree(false);
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language);
                try {
                    startActivityForResult(i, VOICE);
                } catch (Exception e) {
                    web.evaluateJavascript("show('Voice typing is not available on this phone.')", null);
                }
            });
        }

        @JavascriptInterface
        public void handsFree(boolean on, String lang) {
            runOnUiThread(() -> {
                language = lang;
                setHandsFree(on);
            });
        }

        @JavascriptInterface
        public void speak(String text) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ultron");
        }

        /** filesJson maps each path inside the xlsx to its XML. */
        @JavascriptInterface
        public boolean saveExcel(String fileName, String filesJson) {
            Uri uri = null;
            try {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                v.put(MediaStore.MediaColumns.MIME_TYPE,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                JSONObject files = new JSONObject(filesJson);
                try (OutputStream out = getContentResolver().openOutputStream(uri);
                     ZipOutputStream zip = new ZipOutputStream(out)) {
                    for (Iterator<String> it = files.keys(); it.hasNext(); ) {
                        String path = it.next();
                        zip.putNextEntry(new ZipEntry(path));
                        zip.write(files.getString(path).getBytes(StandardCharsets.UTF_8));
                        zip.closeEntry();
                    }
                }
                return true;
            } catch (Exception e) {
                if (uri != null) getContentResolver().delete(uri, null, null);
                return false;
            }
        }
    }
}
