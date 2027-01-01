package io.github.eddiechen1234.pocketinterpreter;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 隨身口譯 Pocket Interpreter — text, voice and face-to-face conversation translation.
 * No ads, no account. ML Kit sends usage data to Google (see docs/privacy.html). Translation engine: see {@link TranslateEngine}.
 */
public class MainActivity extends Activity {

    static final int PERM_REQ = 1;
    static final String PRIVACY_URL = "https://eddiechen1234.github.io/pocket-interpreter/privacy.html";
    static final String SOURCE_URL = "https://github.com/eddiechen1234/pocket-interpreter";
    static final String ISSUES_URL = "https://github.com/eddiechen1234/pocket-interpreter/issues";

    final Handler main = new Handler(Looper.getMainLooper());
    final ExecutorService net = Executors.newSingleThreadExecutor();
    SharedPreferences prefs;
    Ui ui;
    History history;
    TranslateEngine engine;
    TextToSpeech tts;
    boolean ttsReady = false;
    SpeechRecognizer sr;
    /** Incremented for every listen session; callbacks from older (cancelled) sessions are ignored. */
    int session = 0;
    Mic activeMic;

    // Shell
    View header, bottomNav;
    final View[] tabViews = new View[4];
    final ImageView[] navIcons = new ImageView[4];
    final TextView[] navLabels = new TextView[4];
    final View[] navPills = new View[4];
    TextView snack;
    final Runnable hideSnack = () -> snack.animate().alpha(0f).setDuration(250).withEndAction(() -> snack.setVisibility(View.GONE));
    int currentTab = 0;

    // Text tab
    LangSel tFrom, tTo;
    EditText input;
    TextView tCount, tResult, tResultLabel, tBadge;
    View tClear, tResultCard;
    LinearLayout historyList;
    // Voice tab
    LangSel vFrom, vTo;
    Mic vMic;
    TextView vHeard, vResult, vResultLabel;
    View vHeardCard, vResultCard;
    // Conversation tab
    LangSel cA, cB;
    TextView cTextA, cTextB;
    Mic cMicA, cMicB;
    LinearLayout panelA;
    // Phrasebook
    LangSel pTo;
    TextView pSrc, pResult;
    View pResultCard;
    LinearLayout phraseList, catRow;
    ScrollView phraseScroll;
    String category = "全部";

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("vt", MODE_PRIVATE);
        ui = new Ui(this);
        history = new History(prefs);
        engine = new TranslateEngine((msg, err) -> main.post(() -> toast(msg, err)));
        if (Build.VERSION.SDK_INT >= 30) {
            // Edge-to-edge (required from targetSdk 35); insets are applied in buildUi()
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().setStatusBarColor(ui.headerStart);
            getWindow().setNavigationBarColor(ui.surface);
        }
        buildUi();
        if (Build.VERSION.SDK_INT >= 30) {
            // Only valid once the content view (and so the decor view) exists
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
                c.setSystemBarsAppearance(ui.dark ? 0 : WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        }
        tts = new TextToSpeech(getApplicationContext(), s -> {
            ttsReady = s == TextToSpeech.SUCCESS;
            if (!ttsReady) main.post(() -> toast("語音朗讀引擎無法啟動", true));
        });
        int demo = getIntent().getIntExtra("demo", -1);
        if (demo >= 0) startDemo(demo);
        else if (checkSelfPermission("android.permission.RECORD_AUDIO") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, PERM_REQ);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode != PERM_REQ) return;
        boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (!ok) toast("沒有麥克風權限：文字翻譯與常用語仍可使用，語音功能需要麥克風", true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopListening();
        if (tts != null) tts.stop();
    }

    @Override
    protected void onDestroy() {
        releaseRecognizer();
        if (tts != null) tts.shutdown();
        net.shutdownNow();
        engine.close();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ shell

    void buildUi() {
        final LinearLayout root = ui.col();
        root.setBackgroundColor(ui.bg);

        // Header
        LinearLayout h = ui.row();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{ui.headerStart, ui.headerEnd});
        h.setBackground(g);
        h.setPadding(ui.dp(20), ui.dp(14), ui.dp(8), ui.dp(14));
        LinearLayout titles = ui.col();
        titles.addView(ui.text(getString(R.string.app_name), 21, Color.WHITE, true));
        titles.addView(ui.text("可離線翻譯・無廣告・免帳號", 12, 0xD9FFFFFF, false));
        h.addView(titles, ui.weight(1, 0));
        ImageView info = ui.iconButton(R.drawable.ic_info, "關於與隱私權", Color.WHITE, 0, 44, 10);
        info.setOnClickListener(v -> showAbout());
        h.addView(info);
        header = h;
        root.addView(h);

        // Content + snackbar overlay
        FrameLayout content = new FrameLayout(this);
        tabViews[0] = buildTextTab();
        tabViews[1] = buildVoiceTab();
        tabViews[2] = buildConversationTab();
        tabViews[3] = buildPhraseTab();
        for (View v : tabViews) content.addView(v);
        snack = ui.text("", 14, ui.snackText, false);
        snack.setBackground(ui.round(ui.snackBg, 14, 0));
        snack.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        snack.setElevation(ui.dp(6));
        snack.setVisibility(View.GONE);
        snack.setOnClickListener(v -> hideSnack.run());
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        sp.setMargins(ui.dp(12), 0, ui.dp(12), ui.dp(12));
        content.addView(snack, sp);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom navigation
        final LinearLayout nav = ui.row();
        nav.setBackgroundColor(ui.surface);
        nav.setElevation(ui.dp(8));
        nav.setPadding(0, ui.dp(8), 0, ui.dp(8));
        String[] labels = {"翻譯", "語音", "對話", "常用語"};
        int[] icons = {R.drawable.ic_translate, R.drawable.ic_mic, R.drawable.ic_forum, R.drawable.ic_book};
        for (int i = 0; i < 4; i++) {
            final int t = i;
            LinearLayout item = ui.col();
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setBackground(ui.touch(null, ui.round(Color.WHITE, 16, 0)));
            item.setClickable(true);
            item.setContentDescription(labels[i]);
            FrameLayout pill = new FrameLayout(this);
            ImageView ic = ui.icon(icons[i], ui.sub, 24);
            pill.addView(ic, new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER));
            item.addView(pill, ui.size(60, 32, 0));
            TextView lb = ui.text(labels[i], 12, ui.sub, false);
            lb.setGravity(Gravity.CENTER);
            item.addView(lb, ui.full(4));
            item.setOnClickListener(v -> selectTab(t));
            navIcons[i] = ic; navLabels[i] = lb; navPills[i] = pill;
            nav.addView(item, ui.weight(1, 0));
        }
        bottomNav = nav;
        root.addView(nav);

        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((v, in) -> {
                android.graphics.Insets bars = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = in.getInsets(WindowInsets.Type.ime());
                boolean imeOpen = ime.bottom > bars.bottom;
                v.setPadding(bars.left, 0, bars.right, imeOpen ? ime.bottom : 0);
                header.setPadding(ui.dp(20), ui.dp(14) + bars.top, ui.dp(8), ui.dp(14));
                nav.setVisibility(imeOpen ? View.GONE : View.VISIBLE);
                nav.setPadding(0, ui.dp(8), 0, ui.dp(8) + bars.bottom);
                return in;
            });
        }
        setContentView(root);
        selectTab(prefs.getInt("tab", 0));
    }

    void selectTab(int t) {
        if (t < 0 || t > 3) t = 0;
        currentTab = t;
        stopListening();
        prefs.edit().putInt("tab", t).apply();
        for (int i = 0; i < 4; i++) {
            boolean on = i == t;
            tabViews[i].setVisibility(on ? View.VISIBLE : View.GONE);
            navIcons[i].setImageTintList(android.content.res.ColorStateList.valueOf(on ? ui.chipText : ui.sub));
            navLabels[i].setTextColor(on ? ui.text : ui.sub);
            navLabels[i].setTypeface(on ? android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                    : android.graphics.Typeface.DEFAULT);
            navPills[i].setBackground(on ? ui.round(ui.chip, 16, 0) : null);
        }
        hideKeyboard();
    }

    void toast(String msg, boolean error) {
        if (snack == null) return;
        snack.setText(msg);
        snack.setTextColor(error ? (ui.dark ? 0xFFB91C1C : 0xFFFCA5A5) : ui.snackText);
        main.removeCallbacks(hideSnack);
        if (snack.getVisibility() != View.VISIBLE) {
            snack.setAlpha(0f);
            snack.setVisibility(View.VISIBLE);
        }
        snack.animate().alpha(1f).setDuration(200).start();
        main.postDelayed(hideSnack, error ? 5000 : 3500);
    }

    // ------------------------------------------------------------------ shared widgets

    /** A language selection: a pill that opens a searchable list. */
    final class LangSel {
        final String key;
        int idx;
        final TextView pill;
        Runnable onChange;

        LangSel(String key, int def) {
            this.key = key;
            idx = Lang.valid(prefs.getInt(key, def));
            pill = ui.text("", 15, ui.text, true);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setPadding(ui.dp(12), ui.dp(10), ui.dp(8), ui.dp(10));
            pill.setBackground(ui.touchRound(ui.surfaceAlt, 22, ui.line));
            android.graphics.drawable.Drawable d = getDrawable(R.drawable.ic_expand).mutate();
            d.setBounds(0, 0, ui.dp(20), ui.dp(20));
            d.setTint(ui.sub);
            pill.setCompoundDrawablesRelative(null, null, d, null);
            pill.setClickable(true);
            pill.setOnClickListener(v -> pickLanguage(this));
            refresh();
        }

        String tag() { return Lang.tag(idx); }
        String name() { return Lang.name(idx); }

        void set(int i) {
            idx = Lang.valid(i);
            prefs.edit().putInt(key, idx).apply();
            refresh();
            if (onChange != null) onChange.run();
        }

        void refresh() { pill.setText(name()); }
    }

    void pickLanguage(final LangSel sel) {
        LinearLayout box = ui.col();
        box.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        final EditText search = new EditText(this);
        search.setHint("搜尋語言");
        search.setSingleLine(true);
        box.addView(search);
        final ListView list = new ListView(this);
        final List<Integer> shown = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        final ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names);
        list.setAdapter(ad);
        final Runnable filter = () -> {
            String q = search.getText().toString().trim();
            shown.clear(); names.clear();
            for (int i = 0; i < Lang.ALL.length; i++) {
                if (q.isEmpty() || Lang.name(i).contains(q) || Lang.tag(i).toLowerCase(Locale.ROOT).startsWith(q.toLowerCase(Locale.ROOT))) {
                    shown.add(i);
                    names.add((i == sel.idx ? "✓  " : "     ") + Lang.name(i));
                }
            }
            ad.notifyDataSetChanged();
        };
        filter.run();
        box.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(380)));
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle("選擇語言").setView(box)
                .setNegativeButton("取消", null).create();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { filter.run(); }
        });
        list.setOnItemClickListener((AdapterView<?> p, View v, int pos, long id) -> {
            sel.set(shown.get(pos));
            dlg.dismiss();
        });
        dlg.show();
    }

    /** from ⇄ to bar. */
    LinearLayout langBar(final LangSel a, final LangSel b) {
        LinearLayout r = ui.row();
        r.addView(a.pill, ui.weight(1, 0));
        ImageView swap = ui.iconButton(R.drawable.ic_swap, "交換語言", ui.chipText, ui.chip, 44, 10);
        swap.setOnClickListener(v -> {
            int x = a.idx;
            a.set(b.idx);
            b.set(x);
            v.animate().rotationBy(180f).setDuration(250).start();
        });
        r.addView(swap, ui.size(44, 44, 8));
        r.addView(b.pill, ui.weight(1, 8));
        return r;
    }

    /** Speak / copy / share buttons for a result. */
    LinearLayout resultActions(final TextView src, final LangSel lang) {
        LinearLayout r = ui.row();
        ImageView speak = ui.iconButton(R.drawable.ic_volume, "朗讀", ui.chipText, ui.chip, 44, 11);
        speak.setOnClickListener(v -> speak(src.getText().toString(), lang.idx));
        r.addView(speak, ui.size(44, 44, 0));
        ImageView copy = ui.iconButton(R.drawable.ic_copy, "複製", ui.sub, 0, 44, 12);
        copy.setOnClickListener(v -> copy(src.getText().toString()));
        r.addView(copy, ui.size(44, 44, 4));
        ImageView share = ui.iconButton(R.drawable.ic_share, "分享", ui.sub, 0, 44, 12);
        share.setOnClickListener(v -> share(src.getText().toString()));
        r.addView(share, ui.size(44, 44, 0));
        View gap = new View(this);
        r.addView(gap, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView show = ui.text("放大給對方看", 14, ui.chipText, true);
        show.setGravity(Gravity.CENTER_VERTICAL);
        show.setPadding(ui.dp(12), 0, ui.dp(14), 0);
        show.setBackground(ui.touchRound(ui.chip, 22, 0));
        android.graphics.drawable.Drawable fs = getDrawable(R.drawable.ic_fullscreen).mutate();
        fs.setTint(ui.chipText);
        fs.setBounds(0, 0, ui.dp(18), ui.dp(18));
        show.setCompoundDrawables(fs, null, null, null);
        show.setCompoundDrawablePadding(ui.dp(6));
        show.setContentDescription("放大給對方看");
        show.setOnClickListener(v -> showBig(src.getText().toString(), lang.idx));
        r.addView(show, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(44)));
        return r;
    }

    TextView label(String s) {
        TextView t = ui.text(s, 13, ui.sub, false);
        t.setPadding(0, 0, 0, ui.dp(6));
        return t;
    }

    TextView body(float sp) {
        TextView t = ui.text("", sp, ui.text, false);
        t.setTextIsSelectable(true);
        t.setLineSpacing(0, 1.2f);
        return t;
    }

    ScrollView scroll(View child) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        sv.addView(child);
        return sv;
    }

    LinearLayout page() {
        LinearLayout v = ui.col();
        v.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(96)); // room for the snackbar
        return v;
    }

    /** Round microphone button with a pulse ring while listening. */
    final class Mic {
        final LinearLayout root;
        final View ring;
        final ImageView btn;
        final TextView label;
        final String idleLabel;
        final int color;
        ObjectAnimator pulse;

        Mic(int sizeDp, int color, String idleLabel) {
            this.color = color;
            this.idleLabel = idleLabel;
            root = ui.col();
            root.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout f = new FrameLayout(MainActivity.this);
            int box = (int) (sizeDp * 1.4f);
            ring = new View(MainActivity.this);
            ring.setBackground(ui.oval(color));
            ring.setAlpha(0f);
            f.addView(ring, new FrameLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp), Gravity.CENTER));
            btn = ui.iconButton(R.drawable.ic_mic, idleLabel.isEmpty() ? "說話" : idleLabel, Color.WHITE, color, sizeDp, sizeDp / 4);
            btn.setElevation(ui.dp(4));
            f.addView(btn, new FrameLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp), Gravity.CENTER));
            root.addView(f, new LinearLayout.LayoutParams(ui.dp(box), ui.dp(box)));
            label = ui.text(idleLabel, 14, ui.sub, false);
            label.setGravity(Gravity.CENTER);
            if (!idleLabel.isEmpty()) root.addView(label, ui.wrap(0));
        }

        void setActive(boolean on) {
            btn.setImageResource(on ? R.drawable.ic_stop : R.drawable.ic_mic);
            btn.setBackground(ui.touch(ui.oval(on ? ui.danger : color), ui.oval(Color.WHITE)));
            label.setText(on ? "聆聽中…點一下停止" : idleLabel);
            label.setTextColor(on ? ui.danger : ui.sub);
            if (pulse != null) { pulse.cancel(); pulse = null; }
            ring.setBackground(ui.oval(on ? ui.danger : color));
            if (on) {
                pulse = ObjectAnimator.ofPropertyValuesHolder(ring,
                        PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.4f),
                        PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.4f),
                        PropertyValuesHolder.ofFloat(View.ALPHA, 0.45f, 0f));
                pulse.setDuration(1100);
                pulse.setRepeatCount(ValueAnimator.INFINITE);
                pulse.start();
            } else {
                ring.setAlpha(0f);
            }
        }
    }

    // ------------------------------------------------------------------ 翻譯 (text)

    View buildTextTab() {
        LinearLayout v = page();
        tFrom = new LangSel("t_from", 0);
        tTo = new LangSel("t_to", 1);
        v.addView(langBar(tFrom, tTo));

        LinearLayout inCard = ui.card();
        input = new EditText(this);
        input.setHint("輸入要翻譯的文字");
        input.setHintTextColor(ui.sub);
        input.setTextSize(18);
        input.setTextColor(ui.text);
        input.setMinLines(3);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setBackground(null);
        input.setPadding(0, ui.dp(4), 0, ui.dp(4));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        inCard.addView(input);
        LinearLayout actions = ui.row();
        ImageView clear = ui.iconButton(R.drawable.ic_close, "清除", ui.sub, 0, 40, 10);
        clear.setOnClickListener(x -> { input.setText(""); tResultCard.setVisibility(View.GONE); });
        tClear = clear;
        actions.addView(clear, ui.size(40, 40, 0));
        tCount = ui.text("0", 12, ui.sub, false);
        actions.addView(tCount, ui.weight(1, 4));
        final Mic dictate = new Mic(40, ui.accent, "");
        dictate.btn.setContentDescription("用說的輸入");
        dictate.btn.setOnClickListener(x -> {
            if (activeMic == dictate) { stopListening(); return; }
            listen(dictate, tFrom.idx, heard -> {
                String cur = input.getText().toString();
                input.setText(cur.isEmpty() ? heard : cur + " " + heard);
                input.setSelection(input.getText().length());
                doTextTranslate();
            });
        });
        actions.addView(dictate.root, ui.wrap(0));
        TextView go = ui.button("翻譯", R.drawable.ic_translate, true);
        go.setOnClickListener(x -> doTextTranslate());
        actions.addView(go, ui.wrap(4));
        inCard.addView(actions, ui.full(4));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                tCount.setText(s.length() + " 字");
                tClear.setVisibility(s.length() > 0 ? View.VISIBLE : View.INVISIBLE);
            }
        });
        tClear.setVisibility(View.INVISIBLE);
        tCount.setText("0 字");
        v.addView(inCard, ui.full(14));

        LinearLayout out = ui.card();
        out.setBackground(ui.round(ui.surface, 20, ui.primary));
        LinearLayout top = ui.row();
        tResultLabel = ui.text("譯文", 13, ui.chipText, true);
        top.addView(tResultLabel, ui.weight(1, 0));
        tBadge = ui.text("", 11, ui.sub, false);
        tBadge.setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2));
        tBadge.setBackground(ui.round(ui.surfaceAlt, 10, ui.line));
        top.addView(tBadge);
        out.addView(top);
        tResult = body(22);
        out.addView(tResult, ui.full(8));
        out.addView(resultActions(tResult, tTo), ui.full(8));
        tResultCard = out;
        out.setVisibility(View.GONE);
        v.addView(out, ui.full(14));

        LinearLayout hh = ui.row();
        hh.addView(ui.icon(R.drawable.ic_history, ui.sub, 18));
        hh.addView(ui.text("最近翻譯", 15, ui.text, true), ui.weight(1, 8));
        TextView clr = ui.text("清除紀錄", 13, ui.chipText, false);
        clr.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        clr.setBackground(ui.touchRound(Color.TRANSPARENT, 14, 0));
        clr.setOnClickListener(x -> {
            if (history.all().isEmpty()) return;
            new AlertDialog.Builder(this).setMessage("清除所有翻譯紀錄？")
                    .setPositiveButton("清除", (d, w) -> { history.clear(); renderHistory(); })
                    .setNegativeButton("取消", null).show();
        });
        hh.addView(clr);
        v.addView(hh, ui.full(22));
        historyList = ui.col();
        v.addView(historyList, ui.full(4));
        renderHistory();
        return scroll(v);
    }

    void renderHistory() {
        historyList.removeAllViews();
        List<History.Item> items = history.all();
        if (items.isEmpty()) {
            TextView e = ui.text("翻譯過的內容會顯示在這裡，只存在這支手機。", 13, ui.sub, false);
            e.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));
            historyList.addView(e);
            return;
        }
        for (final History.Item it : items) {
            LinearLayout c = ui.col();
            c.setBackground(ui.touchRound(ui.surface, 16, ui.line));
            c.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
            TextView s = ui.text(it.src, 13, ui.sub, false);
            s.setMaxLines(2);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.addView(s);
            TextView r = ui.text(it.out, 16, ui.text, false);
            r.setMaxLines(3);
            r.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.addView(r, ui.full(2));
            int fi = Lang.indexOf(it.from), ti = Lang.indexOf(it.to);
            TextView langs = ui.text((fi >= 0 ? Lang.name(fi) : it.from) + " → " + (ti >= 0 ? Lang.name(ti) : it.to), 11, ui.chipText, false);
            c.addView(langs, ui.full(4));
            c.setClickable(true);
            c.setOnClickListener(x -> {
                if (fi >= 0) tFrom.set(fi);
                if (ti >= 0) tTo.set(ti);
                selectTab(0);
                input.setText(it.src);
                showTextResult(it.out, TranslateEngine.LOCAL);
                ((ScrollView) tabViews[0]).smoothScrollTo(0, 0);
            });
            historyList.addView(c, ui.full(8));
        }
    }

    void showTextResult(String text, int source) {
        tResult.setText(text);
        tResultLabel.setText("譯文・" + tTo.name());
        tBadge.setText(source == TranslateEngine.OFFLINE ? "離線翻譯" : source == TranslateEngine.ONLINE ? "線上翻譯" : "本機");
        tBadge.setVisibility(View.VISIBLE);
        tResultCard.setVisibility(View.VISIBLE);
    }

    void doTextTranslate() {
        String q = input.getText().toString().trim();
        if (q.isEmpty()) { toast("請先輸入文字", true); return; }
        hideKeyboard();
        tResult.setText("翻譯中…");
        tResultLabel.setText("譯文・" + tTo.name());
        tBadge.setVisibility(View.GONE);
        tResultCard.setVisibility(View.VISIBLE);
        translate(q, tFrom, tTo, (r, src) -> {
            showTextResult(r, src);
            speak(r, tTo.idx);
        }, () -> tResult.setText(""));
    }

    // ------------------------------------------------------------------ 語音 (voice)

    View buildVoiceTab() {
        LinearLayout v = page();
        vFrom = new LangSel("v_from", 0);
        vTo = new LangSel("v_to", 1);
        v.addView(langBar(vFrom, vTo));

        LinearLayout micCard = ui.card();
        micCard.setGravity(Gravity.CENTER_HORIZONTAL);
        micCard.setPadding(ui.dp(16), ui.dp(20), ui.dp(16), ui.dp(18));
        vMic = new Mic(88, ui.primary, "點一下開始說話");
        vMic.btn.setOnClickListener(x -> {
            if (activeMic == vMic) { stopListening(); return; }
            listen(vMic, vFrom.idx, heard -> {
                vHeard.setText(heard);
                vHeardCard.setVisibility(View.VISIBLE);
                vResult.setText("翻譯中…");
                vResultLabel.setText("譯文・" + vTo.name());
                vResultCard.setVisibility(View.VISIBLE);
                translate(heard, vFrom, vTo, (r, src) -> { vResult.setText(r); speak(r, vTo.idx); },
                        () -> vResult.setText(""));
            });
        });
        micCard.addView(vMic.root);
        v.addView(micCard, ui.full(14));

        LinearLayout heard = ui.card();
        heard.addView(label("你說的"));
        vHeard = body(18);
        vHeard.setTextColor(ui.sub);
        heard.addView(vHeard);
        vHeardCard = heard;
        heard.setVisibility(View.GONE);
        v.addView(heard, ui.full(14));

        LinearLayout out = ui.card();
        out.setBackground(ui.round(ui.surface, 20, ui.primary));
        vResultLabel = ui.text("譯文", 13, ui.chipText, true);
        out.addView(vResultLabel);
        vResult = body(24);
        out.addView(vResult, ui.full(8));
        out.addView(resultActions(vResult, vTo), ui.full(8));
        vResultCard = out;
        out.setVisibility(View.GONE);
        v.addView(out, ui.full(14));
        return scroll(v);
    }

    // ------------------------------------------------------------------ 對話 (conversation)

    /**
     * Two-sided layout for a phone lying flat between two people.
     * Panel A (top) is rotated 180° for the person across the table; panel B faces the phone owner.
     */
    View buildConversationTab() {
        LinearLayout v = ui.col();
        v.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        cA = new LangSel("c_a", 1);
        cB = new LangSel("c_b", 0);
        cTextA = body(24);
        cTextB = body(24);
        cMicA = new Mic(64, ui.accent, "");
        cMicB = new Mic(64, ui.primary, "");
        panelA = convPanel(cA, cTextA, cMicA, true);
        LinearLayout panelB = convPanel(cB, cTextB, cMicB, false);
        panelA.setRotation(prefs.getBoolean("c_flip", false) ? 0f : 180f);

        LinearLayout mid = ui.row();
        mid.setGravity(Gravity.CENTER);
        mid.setPadding(0, ui.dp(8), 0, ui.dp(8));
        TextView flip = ui.button("翻轉上方", R.drawable.ic_swap_vert, false);
        flip.setTextSize(13);
        flip.setOnClickListener(x -> {
            boolean upright = panelA.getRotation() == 180f;
            panelA.animate().rotation(upright ? 0f : 180f).setDuration(300).start();
            prefs.edit().putBoolean("c_flip", upright).apply();
        });
        mid.addView(flip, ui.wrap(0));
        TextView swap = ui.button("交換", R.drawable.ic_swap, false);
        swap.setTextSize(13);
        swap.setOnClickListener(x -> { int i = cA.idx; cA.set(cB.idx); cB.set(i); });
        mid.addView(swap, ui.wrap(8));
        TextView clear = ui.button("清除", R.drawable.ic_close, false);
        clear.setTextSize(13);
        clear.setOnClickListener(x -> { cTextA.setText(""); cTextB.setText(""); });
        mid.addView(clear, ui.wrap(8));

        v.addView(panelA, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        v.addView(mid);
        v.addView(panelB, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return v;
    }

    LinearLayout convPanel(final LangSel lang, final TextView text, final Mic mic, final boolean isA) {
        LinearLayout p = ui.col();
        p.setBackground(ui.round(isA ? ui.panelA : ui.panelB, 24, 0));
        p.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(8));

        LinearLayout top = ui.row();
        top.addView(lang.pill, ui.wrap(0));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f)); // spacer (a bare View with wrap_content would take all the height)
        ImageView again = ui.iconButton(R.drawable.ic_volume, "再唸一次", isA ? ui.accent : ui.chipText, ui.surface, 44, 11);
        top.addView(again, ui.size(44, 44, 0));
        p.addView(top);

        ScrollView sv = new ScrollView(this);
        text.setPadding(ui.dp(4), ui.dp(10), ui.dp(4), ui.dp(10));
        text.setHint(isA ? "Tap the mic and speak\n按麥克風說話" : "按麥克風說話，翻譯會出現在對面並唸出來");
        text.setHintTextColor(ui.sub);
        text.setTextIsSelectable(false);
        sv.addView(text);
        p.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final View.OnClickListener replay = x -> {
            String t = text.getText().toString();
            if (t.trim().isEmpty() || t.equals("翻譯中…")) { toast("這一側還沒有內容可以唸", true); return; }
            speak(t, lang.idx);
        };
        again.setOnClickListener(replay);
        text.setOnClickListener(replay);

        mic.btn.setOnClickListener(x -> {
            if (activeMic == mic) { stopListening(); return; }
            final LangSel other = isA ? cB : cA;
            final TextView otherText = isA ? cTextB : cTextA;
            listen(mic, lang.idx, heard -> {
                text.setText(heard);           // own side: what I said
                otherText.setText("翻譯中…");   // other side: translation in their language
                translate(heard, lang, other, (r, src) -> { otherText.setText(r); speak(r, other.idx); },
                        () -> otherText.setText(""));
            });
        });
        LinearLayout.LayoutParams mp = ui.wrap(0);
        mp.gravity = Gravity.CENTER_HORIZONTAL;
        p.addView(mic.root, mp);
        return p;
    }

    // ------------------------------------------------------------------ 常用語 (phrasebook)

    View buildPhraseTab() {
        LinearLayout v = page();
        LinearLayout r = ui.row();
        r.addView(ui.text("中文 → ", 15, ui.sub, false));
        pTo = new LangSel("p_to", 1);
        r.addView(pTo.pill, ui.weight(1, 4));
        v.addView(r);

        LinearLayout res = ui.card();
        res.setBackground(ui.round(ui.surface, 20, ui.primary));
        pSrc = ui.text("", 14, ui.sub, false);
        res.addView(pSrc);
        pResult = body(24);
        res.addView(pResult, ui.full(6));
        res.addView(resultActions(pResult, pTo), ui.full(8));
        pResultCard = res;
        res.setVisibility(View.GONE);
        v.addView(res, ui.full(14));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        catRow = ui.row();
        hs.addView(catRow);
        v.addView(hs, ui.full(14));
        phraseList = ui.col();
        v.addView(phraseList, ui.full(6));
        renderPhrases();
        phraseScroll = scroll(v);
        return phraseScroll;
    }

    void renderPhrases() {
        catRow.removeAllViews();
        for (final String c : Lang.CATEGORIES) {
            TextView chip = ui.chip(c, c.equals(category));
            chip.setOnClickListener(x -> { category = c; renderPhrases(); });
            catRow.addView(chip, ui.wrap(catRow.getChildCount() == 0 ? 0 : 8));
        }
        phraseList.removeAllViews();
        for (final String[] ph : Lang.PHRASES) {
            if (!category.equals("全部") && !category.equals(ph[0])) continue;
            LinearLayout item = ui.row();
            item.setBackground(ui.touchRound(ui.surface, 16, ui.line));
            item.setPadding(ui.dp(16), ui.dp(6), ui.dp(8), ui.dp(6));
            item.setClickable(true);
            item.addView(ui.text(ph[1], 16, ui.text, false), ui.weight(1, 0));
            ImageView sp = ui.icon(R.drawable.ic_volume, ui.chipText, 20);
            LinearLayout.LayoutParams spp = ui.size(20, 20, 8);
            spp.setMargins(ui.dp(8), ui.dp(12), ui.dp(8), ui.dp(12));
            item.addView(sp, spp);
            item.setOnClickListener(x -> translatePhrase(ph[1]));
            phraseList.addView(item, ui.full(8));
        }
    }

    void translatePhrase(String phrase) {
        pSrc.setText(phrase);
        pResult.setText("翻譯中…");
        pResultCard.setVisibility(View.VISIBLE);
        phraseScroll.smoothScrollTo(0, 0);
        translate(phrase, Lang.tag(0), pTo.tag(), (r, src) -> { pResult.setText(r); speak(r, pTo.idx); }, () -> pResult.setText(""));
    }

    // ------------------------------------------------------------------ actions

    interface Done { void on(String result, int source); }

    /** Translate in the background; results come back on the main thread. Successful results go to history. */
    void translate(String q, LangSel from, LangSel to, Done done, Runnable failed) {
        translate(q, from.tag(), to.tag(), done, failed);
    }

    void translate(final String q, final String f, final String t, final Done done, final Runnable failed) {
        // Built-in phrases have hand-checked translations: use them instead of machine translation
        final String builtIn = "zh-TW".equals(f) ? Phrasebook.get(q.trim(), t) : null;
        if (builtIn != null) {
            main.post(() -> {
                if (isFinishing()) return;
                history.add(f, t, q, builtIn);
                renderHistory();
                done.on(builtIn, TranslateEngine.LOCAL);
            });
            return;
        }
        net.submit(() -> {
            TranslateEngine.Result r = null;
            String err = null;
            try { r = engine.translate(q, f, t); } catch (Exception e) { err = e.getMessage(); }
            final TranslateEngine.Result result = r;
            final String error = err;
            main.post(() -> {
                if (isFinishing()) return;
                if (result != null) {
                    history.add(f, t, q, result.text);
                    renderHistory();
                    done.on(result.text, result.source);
                } else {
                    failed.run();
                    toast("翻譯失敗：" + error, true);
                }
            });
        });
    }

    void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && input != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
    }

    void copy(String s) {
        if (s.isEmpty() || s.equals("翻譯中…")) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("translation", s));
        if (Build.VERSION.SDK_INT < 33) toast("已複製", false); // Android 13+ shows its own confirmation
    }

    void share(String s) {
        if (s.isEmpty() || s.equals("翻譯中…")) return;
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s);
        startActivity(Intent.createChooser(i, "分享譯文"));
    }

    void speak(String text, int langIdx) {
        if (text == null || text.trim().isEmpty() || text.equals("翻譯中…")) return;
        if (getIntent().getIntExtra("demo", -1) >= 0) return; // silent while taking store screenshots
        if (tts == null || !ttsReady) { toast("語音朗讀引擎尚未就緒", true); return; }
        int r = tts.setLanguage(Locale.forLanguageTag(Lang.tag(langIdx)));
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            toast("手機沒有「" + Lang.name(langIdx) + "」的語音資料，可到 設定 → 文字轉語音 下載", true);
            return;
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pi");
    }

    /** Full-screen card with the translation in very large type, to hold up for the other person. */
    void showBig(final String text, final int langIdx) {
        if (text == null || text.trim().isEmpty() || text.equals("翻譯中…")) return;
        final android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        LinearLayout root = ui.col();
        root.setBackgroundColor(Color.WHITE);
        root.setPadding(ui.dp(24), ui.dp(24), ui.dp(24), ui.dp(24));
        final TextView big = new TextView(this);
        big.setText(text);
        big.setTextColor(0xFF0F172A);
        big.setGravity(Gravity.CENTER);
        big.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        int len = text.codePointCount(0, text.length());
        big.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, len <= 6 ? 72 : len <= 14 ? 54 : len <= 30 ? 40 : len <= 60 ? 30 : 24);
        big.setLineSpacing(0, 1.15f);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        FrameLayout holder = new FrameLayout(this);
        holder.addView(big, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        sv.addView(holder);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        TextView hint = ui.text(Lang.name(langIdx) + "・點文字可朗讀", 14, 0xFF64748B, false);
        hint.setGravity(Gravity.CENTER);
        root.addView(hint, ui.full(8));
        LinearLayout bar = ui.row();
        bar.setGravity(Gravity.CENTER);
        TextView flip = ui.text("↻ 轉向對方", 16, 0xFF1D4ED8, true);
        flip.setGravity(Gravity.CENTER);
        flip.setBackground(ui.touchRound(0xFFEAF1FF, 24, 0));
        flip.setOnClickListener(v -> root.setRotation(root.getRotation() == 0f ? 180f : 0f));
        bar.addView(flip, new LinearLayout.LayoutParams(0, ui.dp(48), 1f));
        TextView close = ui.text("關閉", 16, Color.WHITE, true);
        close.setGravity(Gravity.CENTER);
        close.setBackground(ui.touchRound(0xFF2563EB, 24, 0));
        close.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ui.dp(48), 1f);
        cp.setMargins(ui.dp(12), 0, 0, 0);
        bar.addView(close, cp);
        root.addView(bar, ui.full(12));
        big.setOnClickListener(v -> speak(text, langIdx));
        d.setContentView(root);
        if (d.getWindow() != null) d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        d.show();
    }

    String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    void openUrl(String u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); }
        catch (Exception e) { toast("找不到可以開啟網頁的 App", true); }
    }

    void showAbout() {
        LinearLayout box = ui.col();
        box.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), ui.dp(8));
        TextView msg = ui.text("• 翻譯優先使用 Google ML Kit 離線模型，在手機上完成，文字不會上傳。每種語言第一次使用時會下載約 30MB 的模型。\n"
                + "• 模型還沒下載好、ML Kit 不支援的語言（緬甸文、高棉文、寮文、尼泊爾文、蒙古文），或在 Android 9 以下的手機翻成繁體中文、做繁簡轉換時，會把要翻譯的文字送到 MyMemory 線上翻譯服務，對方會保存這些文字。\n"
                + "• 常用語的英、日、韓、泰、越文是內建的固定翻譯，不需要網路。\n"
                + "• 語音辨識與朗讀使用手機內建的語音服務。\n"
                + "• Google ML Kit 會把裝置資訊、識別碼、效能數據和翻譯的語言組合傳給 Google，用於診斷和使用情形分析。\n"
                + "• 沒有廣告、不需要帳號；設定與翻譯紀錄只存在這支手機。", 14, ui.text, false);
        msg.setLineSpacing(0, 1.25f);
        box.addView(msg);
        String[][] links = {
            {"意見回饋", "market://details?id=" + getPackageName()},
            {"回報問題（GitHub）", ISSUES_URL},
            {"隱私權政策", PRIVACY_URL},
            {"原始碼（Apache-2.0）", SOURCE_URL}
        };
        for (final String[] l : links) {
            TextView t = ui.text(l[0], 15, ui.chipText, true);
            t.setPadding(ui.dp(4), ui.dp(12), ui.dp(4), ui.dp(12));
            t.setBackground(ui.touchRound(Color.TRANSPARENT, 12, 0));
            t.setOnClickListener(x -> {
                if (l[1].startsWith("market:")) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(l[1]))); }
                    catch (Exception e) { openUrl(ISSUES_URL); }
                } else openUrl(l[1]);
            });
            box.addView(t);
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.app_name) + " v" + versionName())
                .setView(sv)
                .setPositiveButton("關閉", null)
                .show();
    }

    // ------------------------------------------------------------------ speech recognition

    interface Heard { void on(String text); }

    void stopListening() {
        session++;
        releaseRecognizer();
        if (activeMic != null) { activeMic.setActive(false); activeMic = null; }
    }

    /**
     * A SpeechRecognizer is used for one session only. Reusing one right after cancel() (or while
     * text-to-speech is still releasing the audio) makes many devices answer ERROR_CLIENT (5).
     */
    void releaseRecognizer() {
        if (sr != null) {
            try { sr.cancel(); } catch (Exception ignored) { }
            try { sr.destroy(); } catch (Exception ignored) { }
            sr = null;
        }
    }

    static String speechError(int e) {
        switch (e) {
            case SpeechRecognizer.ERROR_NO_MATCH: return "沒聽清楚，請再說一次";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "沒有偵測到說話聲";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "語音辨識需要網路，請確認連線";
            case SpeechRecognizer.ERROR_AUDIO: return "麥克風錄音錯誤";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "沒有麥克風權限";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "辨識器忙碌中，請稍後再試";
            case SpeechRecognizer.ERROR_CLIENT: return "語音辨識暫時無法使用，請再按一次麥克風";
            case 10: return "語音辨識請求太頻繁，請稍等幾秒再試";
            case 11: return "語音辨識服務中斷，請再試一次";
            case 12: case 13: return "這個語言不支援語音辨識（可在 Google 語音設定下載離線語言）";
            default: return "語音辨識錯誤（代碼 " + e + "）";
        }
    }

    void listen(final Mic mic, final int fromIdx, final Heard cb) {
        if (checkSelfPermission("android.permission.RECORD_AUDIO") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, PERM_REQ);
            toast("需要麥克風權限才能用語音", true);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("這支手機沒有語音辨識服務（請安裝或啟用 Google App）", true);
            return;
        }
        boolean wasSpeaking = tts != null && tts.isSpeaking();
        if (tts != null) tts.stop();
        stopListening();
        activeMic = mic;
        mic.setActive(true);
        final int mySession = session;
        // Give the audio system a moment after stopping TTS / the previous recognizer
        main.postDelayed(() -> startRecognizer(mySession, fromIdx, cb, true), wasSpeaking ? 400 : 150);
    }

    void startRecognizer(final int mySession, final int fromIdx, final Heard cb, final boolean mayRetry) {
        if (mySession != session || isFinishing()) return; // cancelled meanwhile
        releaseRecognizer();
        sr = SpeechRecognizer.createSpeechRecognizer(this);
        sr.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle params) {}
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float rmsdB) {}
            public void onBufferReceived(byte[] buffer) {}
            public void onEndOfSpeech() {}
            public void onError(int error) {
                if (mySession != session) return; // late error from a session we already cancelled
                if (mayRetry && (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY)) {
                    main.postDelayed(() -> startRecognizer(mySession, fromIdx, cb, false), 500); // one retry, fresh recognizer
                    return;
                }
                stopListening();
                toast(speechError(error), true);
            }
            public void onResults(Bundle results) {
                if (mySession != session) return;
                stopListening();
                ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String heard = list != null && !list.isEmpty() ? list.get(0) : "";
                if (heard.trim().isEmpty()) { toast("沒聽清楚，請再說一次", true); return; }
                cb.on(heard.trim());
            }
            public void onPartialResults(Bundle partialResults) {}
            public void onEvent(int eventType, Bundle params) {}
        });
        String tag = Lang.tag(fromIdx);
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag);
        i.putExtra("android.speech.extra.ONLY_RETURN_LANGUAGE_PREFERENCE", true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        try {
            sr.startListening(i);
        } catch (Exception e) {
            stopListening();
            toast("無法啟動語音辨識：" + e.getMessage(), true);
        }
    }

    // ------------------------------------------------------------------ store screenshots

    /**
     * Fills a tab with sample content for Play Store screenshots:
     * {@code adb shell am start -n <pkg>/.MainActivity --ei demo <0-3>}. Nothing is spoken aloud.
     */
    void startDemo(int tab) {
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        selectTab(tab);
        switch (tab) {
            case 0:
                tFrom.set(0); tTo.set(1);
                input.setText("請問最近的捷運站要怎麼走？");
                doTextTranslate();
                break;
            case 1:
                vFrom.set(0); vTo.set(2);
                vHeard.setText("這附近有好吃的拉麵店嗎？");
                vHeardCard.setVisibility(View.VISIBLE);
                vResult.setText("翻譯中…");
                vResultLabel.setText("譯文・" + vTo.name());
                vResultCard.setVisibility(View.VISIBLE);
                translate(vHeard.getText().toString(), vFrom, vTo, (r, s) -> vResult.setText(r), () -> {});
                break;
            case 2:
                cA.set(1); cB.set(0);
                cTextB.setText("你好！請問洗手間在哪裡？");
                cTextA.setText("翻譯中…");
                translate(cTextB.getText().toString(), cB, cA, (r, s) -> cTextA.setText(r), () -> {});
                break;
            case 3:
                pTo.set(3);
                category = "用餐";
                renderPhrases();
                translatePhrase("有推薦的菜嗎？");
                break;
        }
    }
}
