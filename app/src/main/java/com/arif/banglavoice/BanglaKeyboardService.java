package com.arif.banglavoice;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BanglaKeyboardService extends InputMethodService {
    private FloatingDrawOverlay drawOverlay;
    private LinearLayout keyContainer;
    private PopupWindow previewPop;
    private TextView previewText;
    private final Button[] sugBtns = new Button[3];
    private final String[] sugWords = {"", "", ""};
    private final int[] sugReplace = {0, 0, 0};
    private SharedPreferences mem;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hidePreview = () -> {
        if (previewPop != null && previewPop.isShowing()) previewPop.dismiss();
    };

    private int langMode = 0;
    private int panelMode = 0;
    private int emojiTab = 0;
    private int keyHeightDp = 42;
    private boolean numberMode = false;
    private boolean upperMode = false;
    private boolean sentenceMoodMode = false;
    private boolean drawPreferred = false;
    private String lastWord = "";
    private final StringBuilder currentWord = new StringBuilder();

    private final Map<String, String> shortcuts = new HashMap<>();
    private final Map<String, String> phonetic = new HashMap<>();
    private final Map<String, String> learnedDisp = new HashMap<>();
    private final Map<String, List<String>> nextMap = new HashMap<>();
    private final List<String> enDict = Arrays.asList(
        "about", "achieve", "accommodate", "address", "afternoon", "always",
        "appreciate", "because", "believe", "between", "business", "calendar",
        "comfortable", "complete", "connect", "definitely", "different",
        "embarrass", "english", "environment", "especially", "everyone",
        "example", "experience", "favorite", "friend", "government", "happy",
        "hello", "important", "information", "interesting", "knowledge",
        "language", "message", "morning", "necessary", "number", "opportunity",
        "people", "please", "possible", "problem", "question", "really",
        "receive", "remember", "restaurant", "schedule", "separate", "should",
        "something", "special", "success", "surprise", "thank", "thought",
        "together", "tomorrow", "tonight", "understand", "usually", "welcome"
    );

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        mem = getSharedPreferences("kb_memory", Context.MODE_PRIVATE);
        keyHeightDp = mem.getInt("key_h", 42);
        langMode = mem.getInt("lang_mode", 0);
        drawPreferred = mem.getBoolean("draw_pref", false);
        loadStaticMaps();
        loadMemoryCache();
        initPreviewPopup();
    }

    private void initPreviewPopup() {
        previewText = new TextView(this);
        previewText.setTextColor(Color.WHITE);
        previewText.setTextSize(26f);
        previewText.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#334155"));
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), Color.parseColor("#00E5FF"));
        previewText.setBackground(bg);
        previewPop = new PopupWindow(previewText, dp(52), dp(56), false);
        previewPop.setTouchable(false);
    }

    private void showKeyPreview(View anchor, String label) {
        if (previewPop == null || anchor == null || label.isEmpty()) return;
        handler.removeCallbacks(hidePreview);
        previewText.setText(label);
        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        int x = loc[0] + (anchor.getWidth() - dp(52)) / 2;
        int y = loc[1] - dp(62);
        try {
            if (previewPop.isShowing()) {
                previewPop.update(x, y, dp(52), dp(56));
            } else {
                previewPop.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y);
            }
            handler.postDelayed(hidePreview, 170);
        } catch (Exception ignored) {
        }
    }

    private void loadStaticMaps() {
        shortcuts.put("tki", "tmi");
        shortcuts.put("kmm", "kmn");
        shortcuts.put("slm", "আসসালামু আলাইকুম");
        shortcuts.put("valo", "ভালো আছি");
        shortcuts.put("bhalo", "ভালো আছি");
        shortcuts.put("dhn", "ধন্যবাদ");
        phonetic.put("ami", "আমি");
        phonetic.put("tmi", "তুমি");
        phonetic.put("tumi", "তুমি");
        phonetic.put("apni", "আপনি");
        phonetic.put("kmn", "কেমন");
        phonetic.put("kemon", "কেমন");
        phonetic.put("acho", "আছো");
        phonetic.put("achen", "আছেন");
        phonetic.put("achi", "আছি");
        phonetic.put("valo", "ভালো");
        phonetic.put("bhalo", "ভালো");
        phonetic.put("kharap", "খারাপ");
        phonetic.put("ki", "কী");
        phonetic.put("keno", "কেন");
        phonetic.put("kothay", "কোথায়");
        phonetic.put("kokhon", "কখন");
        phonetic.put("ajke", "আজকে");
        phonetic.put("kal", "কাল");
        phonetic.put("ekhon", "এখন");
        phonetic.put("pore", "পরে");
        phonetic.put("onek", "অনেক");
        phonetic.put("khub", "খুব");
        phonetic.put("sundor", "সুন্দর");
        phonetic.put("bangla", "বাংলা");
        phonetic.put("bangladesh", "বাংলাদেশ");
        phonetic.put("korte", "করতে");
        phonetic.put("parchi", "পারছি");
        phonetic.put("parina", "পারি না");
        phonetic.put("dhonnobad", "ধন্যবাদ");
        phonetic.put("bhalobashi", "ভালোবাসি");
        phonetic.put("valobashi", "ভালোবাসি");
        phonetic.put("mon", "মন");
        phonetic.put("kotha", "কথা");
        phonetic.put("kaj", "কাজ");
        phonetic.put("bari", "বাড়ি");
    }

    private String toBanglaPhonetic(String s) {
        String low = s.toLowerCase();
        if (phonetic.containsKey(low)) return phonetic.get(low);
        return low
            .replace("kh", "খ").replace("gh", "ঘ").replace("ch", "ছ")
            .replace("jh", "ঝ").replace("th", "থ").replace("dh", "ধ")
            .replace("ph", "ফ").replace("bh", "ভ").replace("sh", "শ")
            .replace("ng", "ং").replace("k", "ক").replace("g", "গ")
            .replace("c", "চ").replace("j", "জ").replace("t", "ত")
            .replace("d", "দ").replace("n", "ন").replace("p", "প")
            .replace("f", "ফ").replace("b", "ব").replace("v", "ভ")
            .replace("m", "ম").replace("y", "য়").replace("r", "র")
            .replace("l", "ল").replace("s", "স").replace("h", "হ")
            .replace("a", "া").replace("i", "ি").replace("u", "ু")
            .replace("e", "ে").replace("o", "ো");
    }

    private void loadMemoryCache() {
        learnedDisp.clear();
        nextMap.clear();
        for (Map.Entry<String, ?> e : mem.getAll().entrySet()) {
            String k = e.getKey();
            if (k.startsWith("v_") && e.getValue() instanceof String) {
                learnedDisp.put(k.substring(2), (String) e.getValue());
            } else if (k.startsWith("n_") && e.getValue() instanceof String) {
                List<String> list = new ArrayList<>();
                for (String s : ((String) e.getValue()).split("\\|")) {
                    if (!s.isEmpty()) list.add(s);
                }
                nextMap.put(k.substring(2), list);
            }
        }
    }
    private void styleNavBar() {
        if (getWindow() == null || getWindow().getWindow() == null) return;
        Window w = getWindow().getWindow();
        w.setNavigationBarColor(Color.parseColor("#0F172A"));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            View dec = w.getDecorView();
            int f = dec.getSystemUiVisibility();
            dec.setSystemUiVisibility(f & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    @Override
    public View onCreateInputView() {
        styleNavBar();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        root.setPadding(dp(3), dp(3), dp(3), dp(5));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setPadding(0, dp(1), 0, dp(3));

        Button drawBtn = makeKey("✎", "#7C3AED", 0.6f, 32, 14f);
        drawBtn.setOnClickListener(v -> {
            drawPreferred = true;
            mem.edit().putBoolean("draw_pref", true).apply();
            openDrawOverlay();
        });
        topBar.addView(drawBtn);

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Button sb = makeKey("", "#1E293B", 1.1f, 32, 13f);
            sb.setOnClickListener(v -> applySuggestion(idx));
            sb.setOnLongClickListener(v -> deleteSuggestion(idx));
            sugBtns[i] = sb;
            topBar.addView(sb);
        }

        Button dragH = makeKey("↕", "#334155", 0.55f, 32, 14f);
        dragH.setOnTouchListener(new View.OnTouchListener() {
            float startY;
            int startH;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    startY = e.getRawY();
                    startH = keyHeightDp;
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    int deltaDp = Math.round((startY - e.getRawY()) / getResources().getDisplayMetrics().density / 4f);
                    int next = Math.max(32, Math.min(68, startH + deltaDp));
                    if (next != keyHeightDp) {
                        keyHeightDp = next;
                        renderPanel();
                    }
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    mem.edit().putInt("key_h", keyHeightDp).apply();
                    return true;
                }
                return false;
            }
        });
        topBar.addView(dragH);

        Button setBtn = makeKey("⚙", "#334155", 0.55f, 32, 14f);
        setBtn.setOnClickListener(v -> {
            panelMode = (panelMode == 2) ? 0 : 2;
            renderPanel();
        });
        topBar.addView(setBtn);

        keyContainer = new LinearLayout(this);
        keyContainer.setOrientation(LinearLayout.VERTICAL);

        root.addView(topBar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(36)));
        root.addView(keyContainer);

        renderPanel();
        updateSuggestions();
        return root;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        styleNavBar();
        if (drawPreferred && Settings.canDrawOverlays(this)) {
            openDrawOverlay();
        }
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        if (!drawPreferred && drawOverlay != null) drawOverlay.hide();
        super.onFinishInputView(finishingInput);
    }

    @Override
    public void onWindowHidden() {
        if (!drawPreferred && drawOverlay != null) drawOverlay.hide();
        super.onWindowHidden();
    }

    private void openDrawOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Intent perm = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
            );
            perm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(perm);
            return;
        }
        if (drawOverlay == null) {
            drawOverlay = new FloatingDrawOverlay(this, new FloatingDrawOverlay.Listener() {
                @Override
                public void onCommitWord(String word, boolean addSpace) {
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) ic.commitText(addSpace ? (word + " ") : word, 1);
                    recordWord(word);
                }

                @Override
                public void onSwitchToTyping() {
                    drawPreferred = false;
                    mem.edit().putBoolean("draw_pref", false).apply();
                    requestShowSelf(0);
                }

                @Override
                public void onCloseOverlay() {
                    drawPreferred = false;
                    mem.edit().putBoolean("draw_pref", false).apply();
                    requestHideSelf(0);
                }
            });
        }
        drawOverlay.show();
        requestHideSelf(0);
    }

    private void recordWord(String word) {
        String w = word.trim();
        if (w.length() < 2) return;
        String keyW = w.toLowerCase();
        learnedDisp.put(keyW, w);
        SharedPreferences.Editor ed = mem.edit();
        ed.putString("v_" + keyW, w);
        if (!lastWord.isEmpty()) {
            String prev = lastWord.toLowerCase();
            List<String> cur = nextMap.get(prev);
            List<String> items = new ArrayList<>();
            items.add(w);
            if (cur != null) {
                for (String s : cur) {
                    if (!s.equalsIgnoreCase(w) && items.size() < 4) items.add(s);
                }
            }
            nextMap.put(prev, items);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < items.size(); i++) {
                if (i > 0) sb.append("|");
                sb.append(items.get(i));
            }
            ed.putString("n_" + prev, sb.toString());
        }
        ed.apply();
        lastWord = w;
    }

    private int editDist(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int c = (a.charAt(i - 1) == b.charAt(j - 1)) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + c);
            }
        }
        return d[a.length()][b.length()];
    }
    private Button makeKey(String label, String hex, float weight, int hDp, float sp) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(sp);
        b.setTextColor(Color.WHITE);
        b.setPadding(dp(1), 0, dp(1), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(hex));
        g.setCornerRadius(dp(6));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(hDp), weight);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        b.setLayoutParams(lp);
        return b;
    }

    private void commitTextFast(View v, String txt, boolean isWordChar, boolean showPop) {
        if (v != null) {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if (showPop) showKeyPreview(v, txt);
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(txt, 1);
        sentenceMoodMode = false;
        if (isWordChar) {
            currentWord.append(txt.toLowerCase());
        } else {
            if (currentWord.length() > 0) {
                String raw = currentWord.toString();
                if (langMode == 1) {
                    String bn = toBanglaPhonetic(raw);
                    if (ic != null && !bn.equals(raw)) {
                        ic.deleteSurroundingText(raw.length() + 1, 0);
                        ic.commitText(bn + txt, 1);
                    }
                    recordWord(bn);
                } else {
                    recordWord(raw);
                }
                currentWord.setLength(0);
            }
            if (".".equals(txt) || "।".equals(txt) || "?".equals(txt) || "!".equals(txt)) {
                sentenceMoodMode = true;
            }
        }
        updateSuggestions();
    }

    private void deleteSmart() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) {
            ic.commitText("", 1);
            currentWord.setLength(0);
        } else {
            ic.deleteSurroundingText(1, 0);
            if (currentWord.length() > 0) currentWord.deleteCharAt(currentWord.length() - 1);
        }
        sentenceMoodMode = false;
        updateSuggestions();
    }

    private void renderPanel() {
        keyContainer.removeAllViews();
        if (panelMode == 1) {
            renderEmojiPanel();
            return;
        }
        if (panelMode == 2) {
            renderSettingsPanel();
            return;
        }
        if (langMode == 2 && !numberMode) {
            renderBanglaLayout();
            return;
        }
        String[] rows = numberMode
            ? new String[]{"1234567890", "@#৳%&-+()/", "*\"':;!?।"}
            : new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"};
        String[] topAlt = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
        String[] midAlt = {"@", "#", "&", "*", "-", "+", "!", "?", "(", ")"};
        for (int r = 0; r < rows.length; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER);
            if (r == 2 && !numberMode) {
                Button shift = makeKey(upperMode ? "⬆" : "⇧", "#334155", 1.3f, keyHeightDp, 15f);
                shift.setOnClickListener(v -> {
                    upperMode = !upperMode;
                    renderPanel();
                });
                line.addView(shift);
            }
            char[] chars = rows[r].toCharArray();
            for (int i = 0; i < chars.length; i++) {
                final char c = chars[i];
                final String txt = (!numberMode && upperMode)
                    ? String.valueOf(Character.toUpperCase(c)) : String.valueOf(c);
                Button k = makeKey(txt, "#1E293B", 1f, keyHeightDp, 16f);
                final String alt = (!numberMode && r == 0 && i < topAlt.length)
                    ? topAlt[i] : (!numberMode && r == 1 && i < midAlt.length ? midAlt[i] : null);
                k.setOnClickListener(v -> commitTextFast(v, txt, Character.isLetter(c), true));
                k.setOnLongClickListener(v -> {
                    InputConnection ic = getCurrentInputConnection();
                    if (!numberMode && ic != null && (c == 'a' || c == 'x' || c == 'c' || c == 'v')) {
                        int id = (c == 'a') ? android.R.id.selectAll
                            : (c == 'x') ? android.R.id.cut
                            : (c == 'c') ? android.R.id.copy : android.R.id.paste;
                        ic.performContextMenuAction(id);
                        return true;
                    }
                    if (alt != null) {
                        commitTextFast(v, alt, false, true);
                        return true;
                    }
                    return false;
                });
                line.addView(k);
            }
            if (r == 2) line.addView(makeBackspaceKey());
            keyContainer.addView(line);
        }
        addBottomRow();
    }

    private void renderBanglaLayout() {
        String[] rows = {
            "অআইঈউঊঋএঐও",
            "কখগঘঙচছজঝঞ",
            "টঠডঢণতথদধন",
            "পফবভমযরলশষসহািীুূেৈোৌ্"
        };
        for (int r = 0; r < rows.length; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (char c : rows[r].toCharArray()) {
                final String s = String.valueOf(c);
                Button k = makeKey(s, "#1E293B", 1f, Math.max(32, keyHeightDp - 6), 13f);
                k.setOnClickListener(v -> commitTextFast(v, s, true, true));
                line.addView(k);
            }
            if (r == 3) line.addView(makeBackspaceKey());
            keyContainer.addView(line);
        }
        addBottomRow();
    }
    private Button makeBackspaceKey() {
        Button del = makeKey("⌫", "#991B1B", 1.4f, keyHeightDp, 15f);
        final Runnable repeat = new Runnable() {
            @Override
            public void run() {
                deleteSmart();
                handler.postDelayed(this, 65);
            }
        };
        del.setOnTouchListener(new View.OnTouchListener() {
            float sx;
            boolean swiped;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    sx = e.getRawX();
                    swiped = false;
                    handler.postDelayed(repeat, 340);
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    if (sx - e.getRawX() > dp(24)) {
                        swiped = true;
                        handler.removeCallbacks(repeat);
                        InputConnection ic = getCurrentInputConnection();
                        if (ic != null) ic.deleteSurroundingText(6, 0);
                        sx = e.getRawX();
                    }
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                    handler.removeCallbacks(repeat);
                    if (!swiped) deleteSmart();
                    return true;
                }
                return false;
            }
        });
        return del;
    }

    private void addBottomRow() {
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        Button mode = makeKey(numberMode ? "ABC" : "?123", "#334155", 1.15f, 40, 12f);
        mode.setOnClickListener(v -> {
            numberMode = !numberMode;
            renderPanel();
        });
        Button emo = makeKey("😊", "#334155", 0.85f, 40, 15f);
        emo.setOnClickListener(v -> {
            panelMode = 1;
            renderPanel();
        });
        Button comma = makeKey(",", "#1E293B", 0.7f, 40, 16f);
        comma.setOnClickListener(v -> commitTextFast(v, ",", false, true));

        String langTag = (langMode == 0) ? "EN" : (langMode == 1 ? "অভ্র" : "বাংলা");
        Button space = makeKey("◀ " + langTag + " ▶", "#334155", 2.7f, 40, 12f);
        space.setOnTouchListener(new View.OnTouchListener() {
            float sx;
            boolean slid;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    sx = e.getRawX();
                    slid = false;
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    float dx = e.getRawX() - sx;
                    if (Math.abs(dx) > dp(16)) {
                        moveCursor(dx > 0 ? 1 : -1);
                        sx = e.getRawX();
                        slid = true;
                    }
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    if (!slid) commitTextFast(v, " ", false, false);
                    return true;
                }
                return false;
            }
        });
        space.setOnLongClickListener(v -> {
            langMode = (langMode + 1) % 3;
            mem.edit().putInt("lang_mode", langMode).apply();
            renderPanel();
            return true;
        });

        Button dot = makeKey(".", "#1E293B", 0.7f, 40, 16f);
        dot.setOnClickListener(v -> commitTextFast(v, ".", false, true));
        dot.setOnLongClickListener(v -> {
            commitTextFast(v, "।", false, true);
            return true;
        });
        Button enter = makeKey("↵", "#16A34A", 1.1f, 40, 16f);
        enter.setOnClickListener(v -> commitTextFast(v, "\n", false, false));

        bottom.addView(mode);
        bottom.addView(emo);
        bottom.addView(comma);
        bottom.addView(space);
        bottom.addView(dot);
        bottom.addView(enter);
        keyContainer.addView(bottom);
    }
    private void renderEmojiPanel() {
        String[] tabs = {"😊", "❤️", "👍", "🔥", "★"};
        LinearLayout tabRow = new LinearLayout(this);
        for (int i = 0; i < tabs.length; i++) {
            final int ti = i;
            Button tb = makeKey(tabs[i], emojiTab == i ? "#7C3AED" : "#334155", 1f, 32, 14f);
            tb.setOnClickListener(v -> {
                emojiTab = ti;
                renderPanel();
            });
            tabRow.addView(tb);
        }
        keyContainer.addView(tabRow);
        String[] packs = {
            "😊😁😂🤣😃😄😅😆😉😋😎😍😘🥰😗😙😚🙂🤗🤩🤔🤨😐😑😶🙄😏😣😥😮🤐😯😪😫🥱😴😌😛😜😝🤤😒😓😔😕🙃🤑😲🙁😖😞😟😤😢😭😦😧😨😩🤯😬😰😱🥵🥶😳🤪😵😡😠🤬😷🤒🤕🤢🤮🤧😇🥳🥺🤠🤡",
            "❤️🧡💛💚💙💜🖤🤍🤎💔❣️💕💞💓💗💖💘💝💟💌🫂💑💏🌹🌷🌺🌸🌼🌻💐",
            "👍👎👌🤌🤏✌️🤞🤟🤘🤙👈👉👆🖕👇☝️👏🙌👐🤲🤝🙏✍️💪🦵🦶👀🧠",
            "🔥✨🌟💫⭐⚡💥🎉🎊🎈🎁🎂🍰🍕🍔🍟🍜☕🍵🥤🚗✈️🚀⚽🏏🎮🎵🎶",
            mem.getString("custom_emojis", "🙂😊❤️🔥🎉")
        };
        ScrollView sv = new ScrollView(this);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        List<String> list = new ArrayList<>();
        String src = packs[emojiTab];
        for (int i = 0; i < src.length(); ) {
            int cp = src.codePointAt(i);
            int next = i + Character.charCount(cp);
            while (next < src.length() && (src.codePointAt(next) == 0xFE0F || src.codePointAt(next) == 0x200D)) {
                next += Character.charCount(src.codePointAt(next));
                if (next < src.length() && src.codePointAt(next - 1) == 0x200D) {
                    next += Character.charCount(src.codePointAt(next));
                }
            }
            list.add(src.substring(i, next));
            i = next;
        }
        for (int i = 0; i < list.size(); i += 8) {
            LinearLayout row = new LinearLayout(this);
            for (int j = 0; j < 8; j++) {
                if (i + j < list.size()) {
                    final String em = list.get(i + j);
                    Button b = makeKey(em, "#1E293B", 1f, 38, 17f);
                    b.setOnClickListener(v -> commitTextFast(v, em, false, false));
                    row.addView(b);
                } else {
                    row.addView(makeKey("", "#0F172A", 1f, 38, 10f));
                }
            }
            grid.addView(row);
        }
        sv.addView(grid);
        keyContainer.addView(sv, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(145)));
        LinearLayout foot = new LinearLayout(this);
        Button abc = makeKey("ABC", "#334155", 1.5f, 36, 13f);
        abc.setOnClickListener(v -> {
            panelMode = 0;
            renderPanel();
        });
        foot.addView(abc);
        foot.addView(makeBackspaceKey());
        keyContainer.addView(foot);
    }

    private void renderSettingsPanel() {
        LinearLayout r1 = new LinearLayout(this);
        Button langBtn = makeKey("Mode: " + (langMode == 0 ? "EN" : (langMode == 1 ? "অভ্র" : "বাংলা")), "#7C3AED", 1f, 38, 12f);
        langBtn.setOnClickListener(v -> {
            langMode = (langMode + 1) % 3;
            mem.edit().putInt("lang_mode", langMode).apply();
            renderPanel();
        });
        Button voice = makeKey("Voice App", "#0284C7", 1f, 38, 12f);
        voice.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        });
        Button back = makeKey("Done", "#16A34A", 0.8f, 38, 12f);
        back.setOnClickListener(v -> {
            panelMode = 0;
            renderPanel();
        });
        r1.addView(langBtn);
        r1.addView(voice);
        r1.addView(back);
        keyContainer.addView(r1);

        EditText packInput = new EditText(this);
        packInput.setHint("Paste emojis here...");
        packInput.setTextColor(Color.WHITE);
        packInput.setHintTextColor(Color.GRAY);
        keyContainer.addView(packInput);

        LinearLayout r2 = new LinearLayout(this);
        Button savePack = makeKey("Import Emojis (★)", "#7C3AED", 1f, 36, 12f);
        savePack.setOnClickListener(v -> {
            String txt = packInput.getText().toString().trim();
            if (!txt.isEmpty()) {
                mem.edit().putString("custom_emojis", txt).apply();
                Toast.makeText(this, "Saved to ★ tab", Toast.LENGTH_SHORT).show();
            }
        });
        r2.addView(savePack);
        keyContainer.addView(r2);
    }

    private void updateSuggestions() {
        for (int i = 0; i < 3; i++) {
            sugWords[i] = "";
            sugReplace[i] = 0;
            sugBtns[i].setText("");
        }
        String typed = currentWord.toString();
        List<String> out = new ArrayList<>();
        int rep = typed.length();
        if (sentenceMoodMode) {
            InputConnection ic = getCurrentInputConnection();
            String bf = (ic != null && ic.getTextBeforeCursor(120, 0) != null)
                ? ic.getTextBeforeCursor(120, 0).toString().toLowerCase() : "";
            String[] picks = (bf.contains("?") || bf.contains("kmn") || bf.contains("কেমন"))
                ? new String[]{"🤔", "😊", "কী খবর?"}
                : (bf.contains("kharap") || bf.contains("dukkho") || bf.contains("মন খারাপ"))
                    ? new String[]{"😔", "🫂", "মন খারাপ করো না"}
                    : new String[]{"😊", "😂", "❤️"};
            out.addAll(Arrays.asList(picks));
            rep = 0;
        } else if (!typed.isEmpty()) {
            if (langMode == 1) out.add(toBanglaPhonetic(typed));
            if (shortcuts.containsKey(typed) && !out.contains(shortcuts.get(typed))) out.add(shortcuts.get(typed));
            for (String k : learnedDisp.keySet()) {
                if (out.size() < 3 && (k.startsWith(typed) || editDist(typed, k) <= 1)) {
                    String d = learnedDisp.get(k);
                    if (!d.equalsIgnoreCase(typed) && !out.contains(d)) out.add(d);
                }
            }
            for (String w : enDict) {
                if (out.size() < 3 && (w.startsWith(typed) || (typed.length() >= 3 && editDist(typed, w) <= 1))) {
                    if (!out.contains(w)) out.add(w);
                }
            }
        } else if (!lastWord.isEmpty()) {
            List<String> nx = nextMap.get(lastWord.toLowerCase());
            if (nx != null) out.addAll(nx);
            rep = 0;
        }
        for (int i = 0; i < Math.min(3, out.size()); i++) {
            sugWords[i] = out.get(i);
            sugReplace[i] = rep;
            sugBtns[i].setText(out.get(i));
        }
    }

    private void applySuggestion(int idx) {
        String w = sugWords[idx];
        if (w == null || w.isEmpty()) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (sugReplace[idx] > 0) ic.deleteSurroundingText(sugReplace[idx], 0);
        ic.commitText(w + " ", 1);
        currentWord.setLength(0);
        sentenceMoodMode = false;
        recordWord(w);
        updateSuggestions();
    }

    private boolean deleteSuggestion(int idx) {
        String w = sugWords[idx];
        if (w == null || w.isEmpty()) return false;
        String k = w.toLowerCase();
        learnedDisp.remove(k);
        mem.edit().remove("v_" + k).apply();
        Toast.makeText(this, "Deleted: " + w, Toast.LENGTH_SHORT).show();
        updateSuggestions();
        return true;
    }

    private void moveCursor(int delta) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence before = ic.getTextBeforeCursor(200, 0);
        int pos = (before != null) ? before.length() : 0;
        ic.setSelection(Math.max(0, pos + delta), Math.max(0, pos + delta));
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (previewPop != null && previewPop.isShowing()) previewPop.dismiss();
        if (drawOverlay != null) drawOverlay.hide();
        super.onDestroy();
    }
}
