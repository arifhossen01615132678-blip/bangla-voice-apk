package com.arif.banglavoice;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BanglaKeyboardService extends InputMethodService {
    private FloatingDrawOverlay drawOverlay;
    private LinearLayout topBar;
    private LinearLayout keyContainer;
    private SharedPreferences mem;
    private boolean numberMode = false;
    private boolean emojiMode = false;
    private boolean upperMode = false;
    private boolean sentenceMoodMode = false;
    private String lastCommittedWord = "";
    private final StringBuilder currentWord = new StringBuilder();
    private final Map<String, String> shortcuts = new HashMap<>();

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        mem = getSharedPreferences("kb_memory", Context.MODE_PRIVATE);
        shortcuts.put("tki", "tmi");
        shortcuts.put("kmm", "kmn");
        shortcuts.put("slm", "আসসালামু আলাইকুম");
        shortcuts.put("ami", "আমি");
        shortcuts.put("kmn", "kmn");
        shortcuts.put("valo", "ভালো আছি");
        shortcuts.put("bhalo", "ভালো আছি");
        shortcuts.put("dhn", "ধন্যবাদ");
    }

    @Override
    public View onCreateInputView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        root.setPadding(dp(3), dp(4), dp(3), dp(6));

        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setPadding(0, dp(1), 0, dp(3));

        keyContainer = new LinearLayout(this);
        keyContainer.setOrientation(LinearLayout.VERTICAL);

        root.addView(topBar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(34)));
        root.addView(keyContainer);

        renderKeys();
        refreshTopBar();
        return root;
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
                    if (ic != null) {
                        ic.commitText(addSpace ? (word + " ") : word, 1);
                    }
                    recordWord(word);
                }

                @Override
                public void onRequestKeyboard() {
                    requestShowSelf(0);
                }
            });
        }
        drawOverlay.show();
        requestHideSelf(0);
    }

    private void recordWord(String word) {
        String w = word.trim();
        if (w.isEmpty()) return;
        String keyW = w.toLowerCase();
        int count = mem.getInt("w_" + keyW, 0) + 1;
        SharedPreferences.Editor ed = mem.edit();
        ed.putInt("w_" + keyW, count);
        ed.putString("v_" + keyW, w);
        if (!lastCommittedWord.isEmpty()) {
            String prev = lastCommittedWord.toLowerCase();
            String oldList = mem.getString("n_" + prev, "");
            List<String> items = new ArrayList<>();
            items.add(w);
            for (String s : oldList.split("\\|")) {
                if (!s.isEmpty() && !s.equalsIgnoreCase(w) && items.size() < 4) {
                    items.add(s);
                }
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < items.size(); i++) {
                if (i > 0) sb.append("|");
                sb.append(items.get(i));
            }
            ed.putString("n_" + prev, sb.toString());
        }
        ed.apply();
        lastCommittedWord = w;
    }

    private int editDistance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = (a.charAt(i - 1) == b.charAt(j - 1)) ? 0 : 1;
                d[i][j] = Math.min(
                    Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                    d[i - 1][j - 1] + cost
                );
            }
        }
        return d[a.length()][b.length()];
    }
    private Button makeKey(String label, String hex, float weight, int heightDp, float textSp) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(textSp);
        b.setTextColor(Color.WHITE);
        b.setPadding(dp(2), 0, dp(2), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(hex));
        g.setCornerRadius(dp(7));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(heightDp), weight);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        b.setLayoutParams(lp);
        return b;
    }

    private void commitChar(String txt, boolean isWordChar) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(txt, 1);
        sentenceMoodMode = false;
        if (isWordChar) {
            currentWord.append(txt.toLowerCase());
        } else {
            if (currentWord.length() > 0) {
                recordWord(currentWord.toString());
                currentWord.setLength(0);
            }
            if (".".equals(txt) || "।".equals(txt) || "?".equals(txt) || "!".equals(txt)) {
                sentenceMoodMode = true;
            }
        }
        refreshTopBar();
    }

    private void renderKeys() {
        keyContainer.removeAllViews();
        if (emojiMode) {
            String[][] emRows = {
                {"😊", "😂", "❤️", "🥰", "😍", "😘", "😎", "🤔"},
                {"😔", "😢", "😭", "😠", "😮", "😴", "🤒", "🙏"},
                {"👍", "👏", "🤲", "🔥", "✨", "🎉", "👋", "💯"}
            };
            for (String[] row : emRows) {
                LinearLayout line = new LinearLayout(this);
                line.setOrientation(LinearLayout.HORIZONTAL);
                for (String em : row) {
                    Button b = makeKey(em, "#1E293B", 1f, 44, 18f);
                    b.setOnClickListener(v -> commitChar(em, false));
                    line.addView(b);
                }
                keyContainer.addView(line);
            }
            LinearLayout backRow = new LinearLayout(this);
            Button abc = makeKey("ABC", "#334155", 1f, 40, 14f);
            abc.setOnClickListener(v -> {
                emojiMode = false;
                renderKeys();
            });
            backRow.addView(abc);
            keyContainer.addView(backRow);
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
                Button shift = makeKey(upperMode ? "⬆" : "⇧", "#334155", 1.3f, 44, 15f);
                shift.setOnClickListener(v -> {
                    upperMode = !upperMode;
                    renderKeys();
                });
                line.addView(shift);
            }

            char[] chars = rows[r].toCharArray();
            for (int i = 0; i < chars.length; i++) {
                char c = chars[i];
                String txt = (!numberMode && upperMode)
                    ? String.valueOf(Character.toUpperCase(c))
                    : String.valueOf(c);
                Button k = makeKey(txt, "#1E293B", 1f, 44, 16f);
                final String alt = (!numberMode && r == 0 && i < topAlt.length)
                    ? topAlt[i]
                    : (!numberMode && r == 1 && i < midAlt.length ? midAlt[i] : null);
                k.setOnClickListener(v -> commitChar(txt, Character.isLetter(c)));
                if (alt != null) {
                    k.setOnLongClickListener(v -> {
                        commitChar(alt, false);
                        return true;
                    });
                }
                line.addView(k);
            }

            if (r == 2) {
                Button del = makeKey("⌫", "#991B1B", 1.4f, 44, 16f);
                del.setOnClickListener(v -> {
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) ic.deleteSurroundingText(1, 0);
                    if (currentWord.length() > 0) {
                        currentWord.deleteCharAt(currentWord.length() - 1);
                    }
                    sentenceMoodMode = false;
                    refreshTopBar();
                });
                line.addView(del);
            }
            keyContainer.addView(line);
        }
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);

        Button mode = makeKey(numberMode ? "ABC" : "?123", "#334155", 1.25f, 42, 13f);
        mode.setOnClickListener(v -> {
            numberMode = !numberMode;
            renderKeys();
        });

        Button emo = makeKey("😊", "#334155", 0.9f, 42, 15f);
        emo.setOnClickListener(v -> {
            emojiMode = true;
            renderKeys();
        });

        Button comma = makeKey(",", "#1E293B", 0.8f, 42, 17f);
        comma.setOnClickListener(v -> commitChar(",", false));

        Button space = makeKey("◀  Space  ▶", "#334155", 2.9f, 42, 13f);
        space.setOnTouchListener(new View.OnTouchListener() {
            float startX;
            boolean slid;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    startX = e.getRawX();
                    slid = false;
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    float dx = e.getRawX() - startX;
                    if (Math.abs(dx) > dp(16)) {
                        moveCursor(dx > 0 ? 1 : -1);
                        startX = e.getRawX();
                        slid = true;
                    }
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    if (!slid) commitChar(" ", false);
                    return true;
                }
                return false;
            }
        });

        Button dot = makeKey(".", "#1E293B", 0.8f, 42, 17f);
        dot.setOnClickListener(v -> commitChar(".", false));
        dot.setOnLongClickListener(v -> {
            commitChar("।", false);
            return true;
        });

        Button enter = makeKey("↵", "#16A34A", 1.15f, 42, 17f);
        enter.setOnClickListener(v -> commitChar("\n", false));

        bottom.addView(mode);
        bottom.addView(emo);
        bottom.addView(comma);
        bottom.addView(space);
        bottom.addView(dot);
        bottom.addView(enter);
        keyContainer.addView(bottom);
    }

    private void refreshTopBar() {
        topBar.removeAllViews();
        String typed = currentWord.toString();

        if (sentenceMoodMode) {
            InputConnection ic = getCurrentInputConnection();
            String before = (ic != null && ic.getTextBeforeCursor(120, 0) != null)
                ? ic.getTextBeforeCursor(120, 0).toString().toLowerCase()
                : "";
            int cut = Math.max(
                before.lastIndexOf('.', Math.max(0, before.length() - 2)),
                before.lastIndexOf('।', Math.max(0, before.length() - 2))
            );
            String s = (cut >= 0) ? before.substring(cut + 1) : before;
            String[] picks = s.contains("?") || s.contains("kmn") || s.contains("কেমন")
                ? new String[]{"🤔", "😊", "কী খবর?"}
                : (s.contains("kharap") || s.contains("dukkho") || s.contains("মন খারাপ")
                    ? new String[]{"😔", "🫂", "মন খারাপ করো না"}
                    : (s.contains("love") || s.contains("valo") || s.contains("ভালোবাস")
                        ? new String[]{"❤️", "🥰", "😊"}
                        : new String[]{"😊", "😂", "❤️"}));
            for (String p : picks) addSuggestChip(p, 0, null);
            return;
        }

        if (typed.isEmpty() && lastCommittedWord.isEmpty()) {
            Button drawBtn = makeKey("Draw", "#7C3AED", 1.1f, 30, 12f);
            Button leftBtn = makeKey("◀", "#334155", 0.7f, 30, 12f);
            Button rightBtn = makeKey("▶", "#334155", 0.7f, 30, 12f);
            Button voiceBtn = makeKey("Voice", "#0284C7", 1.1f, 30, 12f);
            drawBtn.setOnClickListener(v -> openDrawOverlay());
            leftBtn.setOnClickListener(v -> moveCursor(-1));
            rightBtn.setOnClickListener(v -> moveCursor(1));
            voiceBtn.setOnClickListener(v -> {
                Intent i = new Intent(this, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            });
            topBar.addView(drawBtn);
            topBar.addView(leftBtn);
            topBar.addView(rightBtn);
            topBar.addView(voiceBtn);
            return;
        }

        List<String> list = new ArrayList<>();
        if (!typed.isEmpty()) {
            String sc = shortcuts.get(typed);
            if (sc != null) list.add(sc);
            for (String k : mem.getAll().keySet()) {
                if (k.startsWith("w_") && list.size() < 3) {
                    String w = k.substring(2);
                    String disp = mem.getString("v_" + w, w);
                    if (!w.equals(typed) && editDistance(typed, w) <= 1 && !list.contains(disp)) {
                        list.add(disp);
                    }
                }
            }
        } else {
            String nexts = mem.getString("n_" + lastCommittedWord.toLowerCase(), "");
            for (String s : nexts.split("\\|")) {
                if (!s.isEmpty() && list.size() < 3) list.add(s);
            }
        }

        if (list.isEmpty()) {
            Button drawBtn = makeKey("Draw", "#7C3AED", 1f, 30, 12f);
            drawBtn.setOnClickListener(v -> openDrawOverlay());
            topBar.addView(drawBtn);
            return;
        }
        for (String s : list) {
            addSuggestChip(s, typed.length(), s);
        }
    }

    private void addSuggestChip(String label, int replaceLen, String deletableWord) {
        Button b = makeKey(label, "#1E293B", 1f, 30, 14f);
        b.setOnClickListener(v -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            if (replaceLen > 0) ic.deleteSurroundingText(replaceLen, 0);
            ic.commitText(label + " ", 1);
            currentWord.setLength(0);
            sentenceMoodMode = false;
            recordWord(label);
            refreshTopBar();
        });
        if (deletableWord != null) {
            b.setOnLongClickListener(v -> {
                String k = deletableWord.toLowerCase();
                mem.edit().remove("w_" + k).remove("v_" + k).apply();
                Toast.makeText(this, "Deleted: " + deletableWord, Toast.LENGTH_SHORT).show();
                refreshTopBar();
                return true;
            });
        }
        topBar.addView(b);
    }

    private void moveCursor(int delta) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence before = ic.getTextBeforeCursor(200, 0);
        int pos = (before != null) ? before.length() : 0;
        int next = Math.max(0, pos + delta);
        ic.setSelection(next, next);
    }

    @Override
    public void onDestroy() {
        if (drawOverlay != null) drawOverlay.hide();
        super.onDestroy();
    }
}
