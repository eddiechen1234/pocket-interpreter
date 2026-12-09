package io.github.eddiechen1234.pocketinterpreter;

import android.icu.text.Transliterator;
import android.os.Build;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;

/**
 * Translation: Google ML Kit on-device models first (downloaded once per language, then offline).
 * MyMemory (api.mymemory.translated.net, no key) is used only while a model is still downloading
 * or for languages ML Kit does not cover.
 *
 * {@link #translate} blocks: call it from a background thread.
 */
final class TranslateEngine {

    /** Progress / outcome messages for the status bar (may be called from any thread). */
    interface Status { void show(String message, boolean error); }

    /** Where a result came from. */
    static final int OFFLINE = 1, ONLINE = 2, LOCAL = 3;

    static final class Result {
        final String text; final int source;
        Result(String text, int source) { this.text = text; this.source = source; }
    }

    private final Status status;
    private final HashMap<String, Translator> translators = new HashMap<>();
    private final HashMap<String, Task<Void>> downloads = new HashMap<>();

    TranslateEngine(Status status) { this.status = status; }

    /** App language tag -> ML Kit language, or null when ML Kit has no model for it. */
    static String mlkitLang(String tag) {
        int dash = tag.indexOf('-');
        return TranslateLanguage.fromLanguageTag(dash > 0 ? tag.substring(0, dash) : tag);
    }

    private static String name(String tag) {
        int i = Lang.indexOf(tag);
        return i >= 0 ? Lang.name(i) : tag;
    }

    private synchronized Translator translator(String a, String b) {
        String k = a + "|" + b;
        Translator t = translators.get(k);
        if (t == null) {
            t = Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(a).setTargetLanguage(b).build());
            translators.put(k, t);
        }
        return t;
    }

    private static boolean modelReady(String lang) throws Exception {
        return Tasks.await(RemoteModelManager.getInstance()
                .isModelDownloaded(new TranslateRemoteModel.Builder(lang).build()), 10, TimeUnit.SECONDS);
    }

    /** Starts (once) the model download for a pair and reports when it is done. */
    private synchronized Task<Void> download(final String from, final String to, String a, String b) {
        final String k = a + "|" + b;
        Task<Void> d = downloads.get(k);
        if (d != null) return d;
        d = translator(a, b).downloadModelIfNeeded(new DownloadConditions.Builder().build());
        downloads.put(k, d);
        d.addOnCompleteListener(t -> {
            synchronized (TranslateEngine.this) { downloads.remove(k); }
            if (t.isSuccessful()) status.show("離線模型下載完成（" + name(from) + " ↔ " + name(to) + "），之後不用網路也能翻譯", false);
            else status.show("離線模型下載失敗，先使用線上翻譯；下次翻譯會再試", true);
        });
        return d;
    }

    /** Simplified -> Traditional Chinese (ML Kit only outputs Simplified). Null if ICU is unavailable (< Android 10). */
    static String toHant(String s) {
        if (Build.VERSION.SDK_INT < 29) return null;
        try { return Transliterator.getInstance("Hans-Hant").transliterate(s); } catch (Throwable e) { return null; }
    }

    static String toHans(String s) {
        if (Build.VERSION.SDK_INT < 29) return null;
        try { return Transliterator.getInstance("Hant-Hans").transliterate(s); } catch (Throwable e) { return null; }
    }

    Result translate(String q, String from, String to) throws Exception {
        if (from.equals(to)) return new Result(q, LOCAL);
        String a = mlkitLang(from), b = mlkitLang(to);

        // 繁體 <-> 簡體 only needs a character conversion
        if (a != null && a.equals(b)) {
            String r = "zh-TW".equals(to) ? toHant(q) : toHans(q);
            return r != null ? new Result(r, LOCAL) : new Result(myMemory(q, from, to), ONLINE);
        }
        // A language ML Kit does not cover (Burmese, Khmer, Lao, Nepali, Mongolian): online only
        if (a == null || b == null) return new Result(myMemory(q, from, to), ONLINE);

        Translator tr = translator(a, b);
        // ML Kit's Chinese model is trained on Simplified text: Traditional input gives clearly worse results
        // (e.g. 拍張照 -> "photo of Zhang Zhao"), so convert it first.
        String mq = q;
        if ("zh-TW".equals(from)) { String s = toHans(q); if (s != null) mq = s; }
        if (modelReady(a) && modelReady(b)) {
            return finish(Tasks.await(tr.translate(mq), 30, TimeUnit.SECONDS), q, from, to);
        }

        // First use of this pair: download the model in the background, translate online meanwhile
        Task<Void> d = download(from, to, a, b);
        status.show("正在下載「" + name(from) + " ↔ " + name(to) + "」離線模型（約 30MB，只需一次），先用線上翻譯…", false);
        try {
            return new Result(myMemory(q, from, to), ONLINE);
        } catch (Exception online) {
            status.show("線上翻譯無法使用（" + online.getMessage() + "），等待離線模型下載完成…", false);
            Tasks.await(d, 180, TimeUnit.SECONDS);
            return finish(Tasks.await(tr.translate(mq), 30, TimeUnit.SECONDS), q, from, to);
        }
    }

    /** ML Kit result post-processing: Traditional Chinese output. */
    private Result finish(String r, String q, String from, String to) {
        if (!"zh-TW".equals(to)) return new Result(r.trim(), OFFLINE);
        String t = toHant(r);
        if (t != null) return new Result(t.trim(), OFFLINE);
        try { return new Result(myMemory(q, from, to), ONLINE); } catch (Exception e) { return new Result(r.trim(), OFFLINE); }
    }

    synchronized void close() {
        for (Translator t : translators.values()) t.close();
        translators.clear();
    }

    // ------------------------------------------------------------------ MyMemory

    private static String readAll(InputStream in) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line).append('\n');
        r.close();
        return sb.toString();
    }

    /** MyMemory free API (no key). Accepts zh-TW / zh-CN tags directly. */
    static String myMemory(String q, String from, String to) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.mymemory.translated.net/get?q="
                + URLEncoder.encode(q, "UTF-8") + "&langpair=" + URLEncoder.encode(from + "|" + to, "UTF-8")).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", "PocketInterpreter (Android)");
        int code = c.getResponseCode();
        if (code != 200) throw new Exception("線上翻譯 HTTP " + code);
        JSONObject o = new JSONObject(readAll(c.getInputStream()));
        int st = o.optInt("responseStatus", 200);
        String t = o.getJSONObject("responseData").optString("translatedText", "");
        if (st != 200 || t.isEmpty()) throw new Exception("線上翻譯：" + o.optString("responseDetails", "失敗"));
        return t.trim();
    }
}
