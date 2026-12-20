package com.arif.banglavoice;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import java.io.File;
import java.io.FileOutputStream;

public class VoiceBridge {
    private final Context ctx;
    private final Runnable onDone;
    private final Handler main = new Handler(Looper.getMainLooper());

    public VoiceBridge(Context ctx, Runnable onDone) {
        this.ctx = ctx.getApplicationContext();
        this.onDone = onDone;
    }

    @JavascriptInterface
    public void setMode(String mode) {
        main.post(() -> {
            if ("floating".equals(mode)) {
                if (!Settings.canDrawOverlays(ctx)) {
                    Intent perm = new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + ctx.getPackageName())
                    );
                    perm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(perm);
                    return;
                }
                Intent svc = new Intent(ctx, FloatingEdgeService.class);
                ctx.startForegroundService(svc);
                if (onDone != null) onDone.run();
            } else {
                ctx.stopService(new Intent(ctx, FloatingEdgeService.class));
                Intent i = new Intent(ctx, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                ctx.startActivity(i);
            }
        });
    }

    @JavascriptInterface
    public void shareMp3To(String base64, String fileName, String target) {
        main.post(() -> {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                File dir = new File(ctx.getCacheDir(), "audio");
                if (!dir.exists()) dir.mkdirs();
                String safeName = (fileName == null || fileName.isEmpty()) ? "bangla-voice.mp3" : fileName;
                File out = new File(dir, safeName);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    fos.write(bytes);
                }

                Uri uri = Uri.parse("content://" + AudioFileProvider.AUTHORITY + "/" + safeName);
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("audio/mpeg");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);

                if ("whatsapp".equals(target)) {
                    send.setPackage("com.whatsapp");
                } else if ("messenger".equals(target)) {
                    send.setPackage("com.facebook.orca");
                }

                try {
                    ctx.startActivity(send);
                } catch (Exception fallback) {
                    send.setPackage(null);
                    Intent chooser = Intent.createChooser(send, "Share Bangla Voice");
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(chooser);
                }
                if (onDone != null) onDone.run();
            } catch (Exception ignored) {
            }
        });
    }
}
