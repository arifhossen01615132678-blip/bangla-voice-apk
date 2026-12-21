package com.arif.banglavoice;

import android.content.Context;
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
        void onCommitWord(String word);
        void onRequestSpace();
        void onRequestBackspace();
    }

    private final Context ctx;
    private final WindowManager wm;
    private final Listener listener;
    private LinearLayout root;
    private WindowManager.LayoutParams params;
    private DrawPad pad;
    private LinearLayout suggestBar;
    private DigitalInkRecognizer recognizer;
    private String lang = "bn";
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
        loadModel("bn");
        buildView();
    }

    private int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    private void loadModel(String tag) {
        lang = tag;
        try {
            DigitalInkRecognitionModelIdentifier id =
                DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag);
            if (id == null) return;
            DigitalInkRecognitionModel model =
                DigitalInkRecognitionModel.builder(id).build();
            RemoteModelManager.getInstance()
                .download(model, new DownloadConditions.Builder().build());
            if (recognizer != null) recognizer.close();
            recognizer = DigitalInkRecognition.getClient(
                DigitalInkRecognizerOptions.builder(model).build()
            );
        } catch (Exception ignored) {
        }
    }
    private Button chip(String text, int bgColor) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(11f);
        b.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(bgColor);
        g.setCornerRadius(dp(8));
        b.setBackground(g);
        b.setPadding(dp(6), 0, dp(6), 0);
        return b;
    }

    private void buildView() {
        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.TRANSPARENT);
        border.setCornerRadius(dp(14));
        border.setStroke(dp(2), Color.parseColor("#00E5FF"));
        root.setBackground(border);

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setPadding(dp(4), dp(4), dp(4), dp(2));

        Button drag = chip("Move", Color.parseColor("#660F172A"));
        Button langBtn = chip("BN", Color.parseColor("#667C3AED"));
        Button colorBtn = chip("Color", Color.parseColor("#660284C7"));
        Button sizeBtn = chip("Size", Color.parseColor("#66475569"));
        Button closeBtn = chip("X", Color.parseColor("#88DC2626"));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(30), 1f);
        lp.setMargins(dp(2), 0, dp(2), 0);
        top.addView(drag, lp);
        top.addView(langBtn, lp);
        top.addView(colorBtn, lp);
        top.addView(sizeBtn, lp);
        top.addView(closeBtn, lp);

        suggestBar = new LinearLayout(ctx);
        suggestBar.setOrientation(LinearLayout.HORIZONTAL);
        suggestBar.setPadding(dp(4), dp(2), dp(4), dp(2));

        pad = new DrawPad(ctx);

        LinearLayout bottom = new LinearLayout(ctx);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(dp(4), dp(2), dp(4), dp(4));

        Button undoBtn = chip("Undo", Color.parseColor("#66475569"));
        Button spaceBtn = chip("Space", Color.parseColor("#66334155"));
        Button delBtn = chip("Del", Color.parseColor("#66991B1B"));
        Button okBtn = chip("Done", Color.parseColor("#8816A34A"));
        bottom.addView(undoBtn, lp);
        bottom.addView(spaceBtn, lp);
        bottom.addView(delBtn, lp);
        bottom.addView(okBtn, lp);

        root.addView(top);
        root.addView(suggestBar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(32)));
        root.addView(pad, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(190)));
        root.addView(bottom);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        int w = Math.round(ctx.getResources().getDisplayMetrics().widthPixels * 0.94f);
        params = new WindowManager.LayoutParams(
            w, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
        params.y = dp(180);

        drag.setOnTouchListener(new View.OnTouchListener() {
            int sy;
            float ty;
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    sy = params.y;
                    ty = e.getRawY();
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    params.y = Math.max(dp(20), sy + Math.round(e.getRawY() - ty));
                    if (root.getWindowToken() != null) wm.updateViewLayout(root, params);
                    return true;
                }
                return false;
            }
        });

        langBtn.setOnClickListener(v -> {
            String next = "bn".equals(lang) ? "en" : "bn";
            langBtn.setText(next.toUpperCase());
            loadModel(next);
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
        undoBtn.setOnClickListener(v -> {
            pad.undo();
            runRecognize();
        });
        spaceBtn.setOnClickListener(v -> {
            commitCurrent(true);
        });
        delBtn.setOnClickListener(v -> listener.onRequestBackspace());
        okBtn.setOnClickListener(v -> commitCurrent(false));
        closeBtn.setOnClickListener(v -> hide());
    }

    private void commitCurrent(boolean addSpace) {
        if (!candidates.isEmpty()) {
            listener.onCommitWord(candidates.get(0));
            pad.clear();
            candidates.clear();
            suggestBar.removeAllViews();
            if (addSpace) listener.onRequestSpace();
        } else if (addSpace) {
            listener.onRequestSpace();
        }
    }

    private void runRecognize() {
        suggestBar.removeAllViews();
        candidates.clear();
        if (recognizer == null || pad.strokes.isEmpty()) return;
        Ink.Builder b = Ink.builder();
        for (List<Ink.Point> pts : pad.strokes) {
            Ink.Stroke.Builder sb = Ink.Stroke.builder();
            for (Ink.Point p : pts) sb.addPoint(p);
            b.addStroke(sb.build());
        }
        recognizer.recognize(b.build()).addOnSuccessListener(res -> {
            suggestBar.removeAllViews();
            candidates.clear();
            int limit = Math.min(3, res.getCandidates().size());
            for (int i = 0; i < limit; i++) {
                String word = res.getCandidates().get(i).getText();
                candidates.add(word);
                Button item = chip(word, Color.parseColor("#880F172A"));
                item.setOnClickListener(v -> {
                    listener.onCommitWord(word);
                    pad.clear();
                    candidates.clear();
                    suggestBar.removeAllViews();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(28), 1f);
                lp.setMargins(dp(2), 0, dp(2), 0);
                suggestBar.addView(item, lp);
            }
        });
    }

    public void toggle() {
        if (root.getWindowToken() == null) wm.addView(root, params);
        else hide();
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
