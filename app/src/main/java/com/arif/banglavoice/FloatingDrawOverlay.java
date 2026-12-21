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
        void onRequestKeyboard();
    }

    private final Context ctx;
    private final WindowManager wm;
    private final Listener listener;
    private final SharedPreferences prefs;
    private LinearLayout root;
    private WindowManager.LayoutParams params;
    private DrawPad pad;
    private LinearLayout suggestBar;
    private DigitalInkRecognizer bnRec;
    private DigitalInkRecognizer enRec;
    private int colorIdx = 0;
    private int widthIdx = 1;
    private final int[] inkColors = {
        Color.parseColor("#00E5FF"),
        Color.parseColor("#F472B6"),
        Color.parseColor("#FACC15"),
        Color.parseColor("#4ADE80")
    };
    private final float[] inkWidths = {6f, 10f, 15f};
    private final List<String> candidates = new ArrayList<>();

    public FloatingDrawOverlay(Context ctx, Listener listener) {
        this.ctx = ctx;
        this.listener = listener;
        this.wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        this.prefs = ctx.getSharedPreferences("draw_overlay_prefs", Context.MODE_PRIVATE);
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

    private Button chip(String text, int bgColor, float textSp) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(textSp);
        b.setTextColor(Color.WHITE);
        b.setPadding(dp(2), 0, dp(2), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(bgColor);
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

        suggestBar = new LinearLayout(ctx);
        suggestBar.setOrientation(LinearLayout.HORIZONTAL);
        suggestBar.setPadding(dp(4), dp(3), dp(4), dp(2));

        pad = new DrawPad(ctx);

        LinearLayout bottom = new LinearLayout(ctx);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(dp(3), dp(2), dp(3), dp(4));

        Button moveBtn = chip("Move", Color.parseColor("#880F172A"), 11f);
        Button undoBtn = chip("Undo", Color.parseColor("#88475569"), 11f);
        Button colorBtn = chip("Clr", Color.parseColor("#880284C7"), 11f);
        Button sizeBtn = chip("Sz", Color.parseColor("#88334155"), 11f);
        Button doneBtn = chip("Done", Color.parseColor("#AA16A34A"), 11f);
        Button kbBtn = chip("⌨", Color.parseColor("#887C3AED"), 12f);
        Button closeBtn = chip("X", Color.parseColor("#AA991B1B"), 11f);
        Button resizeBtn = chip("↘", Color.parseColor("#AA0284C7"), 12f);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(32), 1f);
        lp.setMargins(dp(1), 0, dp(1), 0);
        bottom.addView(moveBtn, lp);
        bottom.addView(undoBtn, lp);
        bottom.addView(colorBtn, lp);
        bottom.addView(sizeBtn, lp);
        bottom.addView(doneBtn, lp);
        bottom.addView(kbBtn, lp);
        bottom.addView(closeBtn, lp);
        bottom.addView(resizeBtn, lp);

        root.addView(suggestBar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(34)));
        root.addView(pad, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(bottom);

        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int savedW = prefs.getInt("w", Math.round(screenW * 0.94f));
        int savedH = prefs.getInt("h", dp(260));
        int savedX = prefs.getInt("x", 0);
        int savedY = prefs.getInt("y", dp(180));

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
            savedW, savedH, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        params.x = savedX;
        params.y = savedY;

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
                    params.width = Math.max(dp(220), sw + Math.round(e.getRawX() - tx));
                    params.height = Math.max(dp(150), sh + Math.round(e.getRawY() - ty));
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

        undoBtn.setOnClickListener(v -> {
            pad.undo();
            runRecognize();
        });
        colorBtn.setOnClickListener(v -> {
            colorIdx = (colorIdx + 1) % inkColors.length;
            pad.invalidate();
        });
        sizeBtn.setOnClickListener(v -> {
            widthIdx = (widthIdx + 1) % inkWidths.length;
            pad.invalidate();
        });
        doneBtn.setOnClickListener(v -> {
            if (!candidates.isEmpty()) {
                listener.onCommitWord(candidates.get(0), true);
                clearPad();
            }
        });
        kbBtn.setOnClickListener(v -> {
            hide();
            listener.onRequestKeyboard();
        });
        closeBtn.setOnClickListener(v -> hide());
    }
    private void clearPad() {
        pad.clear();
        candidates.clear();
        suggestBar.removeAllViews();
    }

    private void runRecognize() {
        suggestBar.removeAllViews();
        candidates.clear();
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
            suggestBar.removeAllViews();
            candidates.clear();
            for (String word : merged) {
                candidates.add(word);
                Button item = chip(word, Color.parseColor("#BB0F172A"), 14f);
                item.setOnClickListener(v -> {
                    listener.onCommitWord(word, true);
                    clearPad();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(30), 1f);
                lp.setMargins(dp(2), 0, dp(2), 0);
                suggestBar.addView(item, lp);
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
                runRecognize();
                return true;
            }
            return false;
        }
    }
}
