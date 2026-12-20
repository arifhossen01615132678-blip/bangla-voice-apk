package com.arif.banglavoice;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

public class FloatingEdgeService extends Service {
    public static final String APP_URL =
                "https://" + "arifhossen01615132678-blip" + ".github.io" + "/bangla-tts-api/";

    private static final String CHANNEL_ID = "bangla_voice_edge";

    private WindowManager wm;
    private View handleView;
    private WindowManager.LayoutParams handleParams;
    private LinearLayout cardView;
    private WindowManager.LayoutParams cardParams;
    private WebView webView;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startEdgeNotification();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        setupHandle();
        setupCard();
    }

    private void startEdgeNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID,
                "Bangla Voice Floating",
                NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
            Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Bangla Voice")
                .setContentText("Floating edge handle is active")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .build();
            startForeground(101, n);
        }
    }

    private void setupHandle() {
        FrameLayout box = new FrameLayout(this);
        View pill = new View(this);
        GradientDrawable grad = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{
                Color.parseColor("#00E5FF"),
                Color.parseColor("#7C3AED"),
                Color.parseColor("#EC4899")
            }
        );
        float r = dp(10);
        grad.setCornerRadii(new float[]{r, r, 0, 0, 0, 0, r, r});
        pill.setBackground(grad);

        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(dp(9), dp(76));
        pillLp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        box.addView(pill, pillLp);
        handleView = box;

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        handleParams = new WindowManager.LayoutParams(
            dp(26),
            dp(88),
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        );
        handleParams.gravity = Gravity.END | Gravity.TOP;
        handleParams.x = 0;
        handleParams.y = dp(260);

        handleView.setOnTouchListener(new View.OnTouchListener() {
            int startY;
            float touchY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    startY = handleParams.y;
                    touchY = e.getRawY();
                    moved = false;
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    int dy = Math.round(e.getRawY() - touchY);
                    if (Math.abs(dy) > dp(6)) moved = true;
                    handleParams.y = Math.max(dp(40), startY + dy);
                    wm.updateViewLayout(handleView, handleParams);
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    if (!moved) showCard();
                    return true;
                }
                return false;
            }
        });

        wm.addView(handleView, handleParams);
    }

    private void setupCard() {
        cardView = new LinearLayout(this);
        cardView.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#0F172A"));
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), Color.parseColor("#475569"));
        cardView.setBackground(bg);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.END);
        bar.setPadding(dp(8), dp(6), dp(8), dp(2));

        Button fullBtn = new Button(this);
        fullBtn.setText("Full");
        fullBtn.setTextColor(Color.WHITE);
        fullBtn.setBackgroundColor(Color.parseColor("#334155"));
        fullBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            stopSelf();
        });

        Button hideBtn = new Button(this);
        hideBtn.setText("Hide");
        hideBtn.setTextColor(Color.WHITE);
        hideBtn.setBackgroundColor(Color.parseColor("#DC2626"));
        hideBtn.setOnClickListener(v -> hideCard());

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(36)
        );
        btnLp.setMargins(dp(6), 0, 0, 0);
        bar.addView(fullBtn, btnLp);
        bar.addView(hideBtn, btnLp);

        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new VoiceBridge(this, () -> hideCard()), "AndroidBridge");
        webView.loadUrl(APP_URL);

        cardView.addView(bar);
        cardView.addView(webView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(430)
        ));

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE;

        int width = Math.round(getResources().getDisplayMetrics().widthPixels * 0.92f);
        cardParams = new WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        );
        cardParams.gravity = Gravity.CENTER;
    }

    private void showCard() {
        if (handleView.getWindowToken() != null) wm.removeView(handleView);
        if (cardView.getWindowToken() == null) wm.addView(cardView, cardParams);
    }

    private void hideCard() {
        if (cardView.getWindowToken() != null) wm.removeView(cardView);
        if (handleView.getWindowToken() == null) wm.addView(handleView, handleParams);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (webView != null) webView.destroy();
        if (handleView != null && handleView.getWindowToken() != null) wm.removeView(handleView);
        if (cardView != null && cardView.getWindowToken() != null) wm.removeView(cardView);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
