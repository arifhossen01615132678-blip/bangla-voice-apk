package com.arif.banglavoice;

import android.content.Intent;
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
import java.util.HashMap;
import java.util.Map;

public class BanglaKeyboardService extends InputMethodService {
    private FloatingDrawOverlay drawOverlay;
    private LinearLayout suggestionBar;
    private LinearLayout keyContainer;
    private boolean numberMode = false;
    private boolean upperMode = false;
    private final StringBuilder currentWord = new StringBuilder();
    private final Map<String, String> shortcuts = new HashMap<>();

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        shortcuts.put("tki", "কেমন আছো");
        shortcuts.put("slm", "আসসালামু আলাইকুম");
        shortcuts.put("ami", "আমি");
        shortcuts.put("kmn", "কেমন");
        shortcuts.put("valo", "ভালো আছি");
        shortcuts.put("bhalo", "ভালো আছি");
        shortcuts.put("dhn", "ধন্যবাদ");
    }

    @Override
    public View onCreateInputView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        root.setPadding(dp(4), dp(6), dp(4), dp(8));

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);

        Button drawBtn = makeKey("Draw", "#7C3AED", 1.2f);
        Button leftBtn = makeKey("◀", "#334155", 0.7f);
        Button rightBtn = makeKey("▶", "#334155", 0.7f);
        Button voiceBtn = makeKey("Voice", "#0284C7", 1.1f);

        drawBtn.setOnClickListener(v -> openDrawOverlay());
        leftBtn.setOnClickListener(v -> moveCursor(-1));
        rightBtn.setOnClickListener(v -> moveCursor(1));
        voiceBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        });

        toolbar.addView(drawBtn);
        toolbar.addView(leftBtn);
        toolbar.addView(rightBtn);
        toolbar.addView(voiceBtn);

        suggestionBar = new LinearLayout(this);
        suggestionBar.setOrientation(LinearLayout.HORIZONTAL);
        suggestionBar.setPadding(0, dp(3), 0, dp(3));

        keyContainer = new LinearLayout(this);
        keyContainer.setOrientation(LinearLayout.VERTICAL);

        root.addView(toolbar);
        root.addView(suggestionBar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(34)));
        root.addView(keyContainer);

        renderKeys();
        refreshSuggestions();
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
                public void onCommitWord(String word) {
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) ic.commitText(word, 1);
                }

                @Override
                public void onRequestSpace() {
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) ic.commitText(" ", 1);
                }

                @Override
                public void onRequestBackspace() {
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) ic.deleteSurroundingText(1, 0);
                }
            });
        }
        drawOverlay.toggle();
    }
    private Button makeKey(String label, String hex, float weight) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14f);
        b.setTextColor(Color.WHITE);
        b.setPadding(0, 0, 0, 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(hex));
        g.setCornerRadius(dp(7));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), weight);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        b.setLayoutParams(lp);
        return b;
    }

    private void renderKeys() {
        keyContainer.removeAllViews();
        String[] rows = numberMode
            ? new String[]{"1234567890", "@#৳%&-+()/", "*\"':;!?.,"}
            : new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"};

        for (int r = 0; r < rows.length; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER);

            if (r == 2 && !numberMode) {
                Button shift = makeKey(upperMode ? "UP" : "up", "#334155", 1.3f);
                shift.setOnClickListener(v -> {
                    upperMode = !upperMode;
                    renderKeys();
                });
                line.addView(shift);
            }

            for (char c : rows[r].toCharArray()) {
                String txt = (!numberMode && upperMode)
                    ? String.valueOf(Character.toUpperCase(c))
                    : String.valueOf(c);
                Button k = makeKey(txt, "#1E293B", 1f);
                k.setOnClickListener(v -> {
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) ic.commitText(txt, 1);
                    if (Character.isLetter(c)) currentWord.append(Character.toLowerCase(c));
                    else currentWord.setLength(0);
                    refreshSuggestions();
                });
                line.addView(k);
            }

            if (r == 2) {
                Button del = makeKey("Del", "#991B1B", 1.4f);
                del.setOnClickListener(v -> {
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) ic.deleteSurroundingText(1, 0);
                    if (currentWord.length() > 0) {
                        currentWord.deleteCharAt(currentWord.length() - 1);
                    }
                    refreshSuggestions();
                });
                line.addView(del);
            }
            keyContainer.addView(line);
        }

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);

        Button mode = makeKey(numberMode ? "ABC" : "123", "#334155", 1.2f);
        mode.setOnClickListener(v -> {
            numberMode = !numberMode;
            renderKeys();
        });

        Button space = makeKey("Space (slide cursor)", "#334155", 3.6f);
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
                    if (!slid) {
                        InputConnection ic = getCurrentInputConnection();
                        if (ic != null) ic.commitText(" ", 1);
                        currentWord.setLength(0);
                        refreshSuggestions();
                    }
                    return true;
                }
                return false;
            }
        });

        Button enter = makeKey("Enter", "#16A34A", 1.4f);
        enter.setOnClickListener(v -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.commitText("\n", 1);
            currentWord.setLength(0);
            refreshSuggestions();
        });

        bottom.addView(mode);
        bottom.addView(space);
        bottom.addView(enter);
        keyContainer.addView(bottom);
    }

    private void refreshSuggestions() {
        suggestionBar.removeAllViews();
        String typed = currentWord.toString();
        String mapped = shortcuts.get(typed);
        if (mapped != null) addChip(mapped, typed.length());
        addChip("😊", 0);
        addChip("❤️", 0);
        addChip("🤔", 0);
    }

    private void addChip(String label, int replaceLen) {
        Button b = makeKey(label, "#1E293B", 1f);
        b.setTextSize(13f);
        b.setOnClickListener(v -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            if (replaceLen > 0) ic.deleteSurroundingText(replaceLen, 0);
            ic.commitText(label, 1);
            if (replaceLen > 0) currentWord.setLength(0);
            refreshSuggestions();
        });
        suggestionBar.addView(b);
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
