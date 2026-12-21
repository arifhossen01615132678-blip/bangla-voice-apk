package com.arif.banglavoice;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer;
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions;
import com.google.mlkit.vision.digitalink.recognition.Ink;
import java.util.ArrayList;
import java.util.List;

public class FloatingDrawOverlay {
    public interface Listener {
        void onCommitWord(String word, boolean addSpace);
        void onSwitchToTyping();
        void onCloseOverlay();
    }

    private final Context ctx;
    private final WindowManager wm;
    private final Listener listener;
    private final SharedPreferences prefs;
    private LinearLayout root;
    private WindowManager.LayoutParams params;
    private DrawPad pad;
    private final Button[] sugBtns = new Button[3];
    private final List<String> candidates = new ArrayList<>();
    private DigitalInkRecognizer bnRec;
    private DigitalInkRecognizer enRec;
    private boolean letterMode = false;
    private int colorIdx = 0;
    private int widthIdx = 1;
    private long lastUpTime = 0L;
    private final int[] inkColors = {
        Color.parseColor("#00E5FF"),
        Color.parseColor("#F472B6"),
        Color.parseColor("#FACC15"),
        Color.parseColor("#4ADE80")
    };
    private final float[] inkWidths = {6f, 10f, 15f};

    public FloatingDrawOverlay(Context ctx, Listener listener) {
        this.ctx = ctx;
        this.listener = listener;
        this.wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        this.prefs = ctx.getSharedPreferences("draw_overlay_prefs", Context.MODE_PRIVATE);
        this.letterMode = prefs.getBoolean("letter_mode", false);
        bnRec = initModel("bn");
        enRec = initModel("en");
        buildView();
    }

    private int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    private DigitalInkRecognizer initModel(String tag) {
        try {
            DigitalInkRecognitionModelIdentifier id =
                DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag);
            if (id == null) return null;
            DigitalInkRecognitionModel model =
                DigitalInkRecognitionModel.builder(id).build();
            RemoteModelManager.getInstance()
                .download(model, new DownloadConditions.Builder().build());
            return DigitalInkRecognition.getClient(
                DigitalInkRecognizerOptions.builder(model).build()
            );
        } catch (Exception e) {
            return null;
        }
    }

    private Button iconBtn(String glyph, String bgHex, float sp) {
        Button b = new Button(ctx);
        b.setText(glyph);
        b.setAllCaps(false);
        b.setTextSize(sp);
        b.setTextColor(Color.WHITE);
        b.setPadding(0, 0, 0, 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(bgHex));
        g.setCornerRadius(dp(7));
        b.setBackground(g);
        return b;
    }
    private void buildView() {
        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.TRANSPARENT);
        border.setCornerRadius(dp(12));
        border.setStroke(dp(2), Color.parseColor("#00E5FF"));
        root.setBackground(border);

        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.HORIZONTAL);

        pad = new DrawPad(ctx);

        LinearLayout rightCol = new LinearLayout(ctx);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setPadding(dp(2), dp(3), dp(3), dp(2));

        Button modeBtn = iconBtn(letterMode ? "L" : "W", "#997C3AED", 12f);
        Button doneBtn = iconBtn("✓", "#AA16A34A", 14f);
        Button undoBtn = iconBtn("↩", "#99475569", 13f);
        Button kbBtn = iconBtn("⌨", "#990284C7", 13f);
        Button moveBtn = iconBtn("✥", "#990F172A", 13f);
        Button colorBtn = iconBtn("●", "#990284C7", 13f);
        Button sizeBtn = iconBtn("━", "#99334155", 13f);
        Button closeBtn = iconBtn("✕", "#AA991B1B", 12f);

        Button[] colBtns = {modeBtn, doneBtn, undoBtn, kbBtn, moveBtn, colorBtn, sizeBtn, closeBtn};
        for (Button b : colBtns) {
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            );
            clp.setMargins(0, dp(1), 0, dp(1));
            rightCol.addView(b, clp);
        }

        body.addView(pad, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        body.addView(rightCol, new LinearLayout.LayoutParams(
            dp(34), LinearLayout.LayoutParams.MATCH_PARENT));

        LinearLayout bottomRow = new LinearLayout(ctx);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setPadding(dp(3), dp(2), dp(3), dp(3));

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Button sb = iconBtn("", "#BB0F172A", 14f);
            sb.setOnClickListener(v -> {
                if (idx < candidates.size()) {
                    listener.onCommitWord(candidates.get(idx), !letterMode);
                    clearPad();
                }
            });
            sugBtns[i] = sb;
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(32), 1f);
            slp.setMargins(dp(1), 0, dp(1), 0);
            bottomRow.addView(sb, slp);
        }

        Button resizeBtn = iconBtn("↘", "#AA0284C7", 13f);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(32), dp(32));
        rlp.setMargins(dp(2), 0, 0, 0);
        bottomRow.addView(resizeBtn, rlp);

        root.addView(body, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(bottomRow, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(37)));

        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
            prefs.getInt("w", Math.round(screenW * 0.94f)),
            prefs.getInt("h", dp(285)),
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        params.x = prefs.getInt("x", 0);
        params.y = prefs.getInt("y", dp(190));

        moveBtn.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy;
            float tx, ty;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    sx = params.x;
                    sy = params.y;
                    tx = e.getRawX();
                    ty = e.getRawY();
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    params.x = sx + Math.round(e.getRawX() - tx);
                    params.y = Math.max(dp(20), sy + Math.round(e.getRawY() - ty));
                    if (root.getWindowToken() != null) wm.updateViewLayout(root, params);
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    prefs.edit().putInt("x", params.x).putInt("y", params.y).apply();
                    return true;
                }
                return false;
            }
        });

        resizeBtn.setOnTouchListener(new View.OnTouchListener() {
            int sw, sh;
            float tx, ty;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    sw = params.width;
                    sh = params.height;
                    tx = e.getRawX();
                    ty = e.getRawY();
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    params.width = Math.max(dp(210), sw + Math.round(e.getRawX() - tx));
                    params.height = Math.max(dp(190), sh + Math.round(e.getRawY() - ty));
                    if (root.getWindowToken() != null) wm.updateViewLayout(root, params);
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    prefs.edit().putInt("w", params.width).putInt("h", params.height).apply();
                    return true;
                }
                return false;
            }
        });

        modeBtn.setOnClickListener(v -> {
            letterMode = !letterMode;
            modeBtn.setText(letterMode ? "L" : "W");
            prefs.edit().putBoolean("letter_mode", letterMode).apply();
            clearPad();
        });
        doneBtn.setOnClickListener(v -> {
            if (!candidates.isEmpty()) {
                listener.onCommitWord(candidates.get(0), !letterMode);
                clearPad();
            }
        });
        undoBtn.setOnClickListener(v -> {
            pad.undo();
            runRecognize();
        });
        kbBtn.setOnClickListener(v -> {
            hide();
            listener.onSwitchToTyping();
        });
        colorBtn.setOnClickListener(v -> {
            colorIdx = (colorIdx + 1) % inkColors.length;
            pad.invalidate();
        });
        sizeBtn.setOnClickListener(v -> {
            widthIdx = (widthIdx + 1) % inkWidths.length;
            pad.invalidate();
        });
        closeBtn.setOnClickListener(v -> {
            hide();
            listener.onCloseOverlay();
        });
    }
    private void clearPad() {
        pad.clear();
        candidates.clear();
        for (Button b : sugBtns) b.setText("");
    }

    private void runRecognize() {
        candidates.clear();
        for (Button b : sugBtns) b.setText("");
        if (pad.strokes.isEmpty()) return;
        Ink.Builder b = Ink.builder();
        for (List<Ink.Point> pts : pad.strokes) {
            Ink.Stroke.Builder sb = Ink.Stroke.builder();
            for (Ink.Point p : pts) sb.addPoint(p);
            b.addStroke(sb.build());
        }
        Ink ink = b.build();
        List<String> bnList = new ArrayList<>();
        List<String> enList = new ArrayList<>();
        final int[] done = {0};
        Runnable merge = () -> {
            done[0]++;
            if (done[0] < 2) return;
            List<String> merged = new ArrayList<>();
            boolean hasLatin = false;
            for (String s : enList) {
                if (s.matches("[A-Za-z0-9']+")) hasLatin = true;
            }
            if (!bnList.isEmpty()) merged.add(bnList.get(0));
            if (hasLatin && !enList.isEmpty() && !merged.contains(enList.get(0))) {
                merged.add(enList.get(0));
            }
            for (String s : bnList) {
                if (merged.size() < 3 && !merged.contains(s)) merged.add(s);
            }
            for (String s : enList) {
                if (merged.size() < 3 && !merged.contains(s)) merged.add(s);
            }
            candidates.clear();
            candidates.addAll(merged);
            for (int i = 0; i < 3; i++) {
                sugBtns[i].setText(i < candidates.size() ? candidates.get(i) : "");
            }
        };

        if (bnRec != null) {
            bnRec.recognize(ink).addOnSuccessListener(r -> {
                for (int i = 0; i < Math.min(3, r.getCandidates().size()); i++) {
                    bnList.add(r.getCandidates().get(i).getText());
                }
                merge.run();
            }).addOnFailureListener(e -> merge.run());
        } else {
            merge.run();
        }
        if (enRec != null) {
            enRec.recognize(ink).addOnSuccessListener(r -> {
                for (int i = 0; i < Math.min(3, r.getCandidates().size()); i++) {
                    enList.add(r.getCandidates().get(i).getText());
                }
                merge.run();
            }).addOnFailureListener(e -> merge.run());
        } else {
            merge.run();
        }
    }

    public void show() {
        if (root.getWindowToken() == null) wm.addView(root, params);
    }

    public void hide() {
        if (root.getWindowToken() != null) wm.removeView(root);
    }

    private class DrawPad extends View {
        final List<Path> paths = new ArrayList<>();
        final List<List<Ink.Point>> strokes = new ArrayList<>();
        private Path curPath;
        private List<Ink.Point> curPts;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        DrawPad(Context c) {
            super(c);
            setBackgroundColor(Color.TRANSPARENT);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        void undo() {
            if (!paths.isEmpty()) paths.remove(paths.size() - 1);
            if (!strokes.isEmpty()) strokes.remove(strokes.size() - 1);
            invalidate();
        }

        void clear() {
            paths.clear();
            strokes.clear();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            paint.setColor(inkColors[colorIdx]);
            paint.setStrokeWidth(inkWidths[widthIdx]);
            for (Path p : paths) canvas.drawPath(p, paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            long t = e.getEventTime();
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                if (letterMode && !candidates.isEmpty() && (t - lastUpTime) > 900L) {
                    listener.onCommitWord(candidates.get(0), false);
                    clearPad();
                }
                curPath = new Path();
                curPath.moveTo(x, y);
                paths.add(curPath);
                curPts = new ArrayList<>();
                curPts.add(Ink.Point.create(x, y, t));
                strokes.add(curPts);
                invalidate();
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE && curPath != null) {
                curPath.lineTo(x, y);
                curPts.add(Ink.Point.create(x, y, t));
                invalidate();
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_UP) {
                lastUpTime = t;
                runRecognize();
                return true;
            }
            return false;
        }
    }
}
