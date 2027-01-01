package com.xdotdex.dexbrowser;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Native in-app Transfer screen. The Transfer button opens THIS screen,
 * not a browser tab / website page: no address bar, no tab, native
 * header with Back + Close. Inside it runs the existing Dexter Drop
 * Transfer system (own signal/TURN, device code, peer connect,
 * same-WiFi list, live clipboard, file send/receive with progress),
 * so it stays fully compatible with the web side. A foreground
 * service keeps the transfer alive when the app is backgrounded.
 */
public class TransferActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }


    // CSS-style pulse/glow/float for header buttons (Back/Close),
    // same as MainActivity: transform/alpha only, layout never
    // moves, reduced-motion respected.
    private void animateBtn(View v, int pos) {
        boolean reducedMotion = android.provider.Settings.Global.getFloat(
            getContentResolver(),
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        if (reducedMotion) return;
        long delay = pos * 160L;
        for (String prop : new String[]{"scaleX", "scaleY"}) {
            android.animation.ObjectAnimator a =
                android.animation.ObjectAnimator.ofFloat(v, prop, 1f, 1.08f);
            a.setDuration(1100);
            a.setStartDelay(delay);
            a.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            a.start();
        }
        android.animation.ObjectAnimator glow =
            android.animation.ObjectAnimator.ofFloat(v, "alpha", 0.78f, 1f);
        glow.setDuration(850);
        glow.setStartDelay(delay);
        glow.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        glow.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        glow.start();
        android.animation.ObjectAnimator floatY =
            android.animation.ObjectAnimator.ofFloat(
                v, "translationY", -dp(2), dp(2));
        floatY.setDuration(1100);
        floatY.setStartDelay(delay);
        floatY.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        floatY.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        floatY.start();
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B1026);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), dp(14), dp(8), dp(14));
        header.setMinimumHeight(dp(72));
        header.setBackgroundColor(0xFF141B3D);

        Button back = new Button(this);
        back.setText("‹ Back");
        back.setTextColor(Color.WHITE);
        back.setBackgroundColor(Color.TRANSPARENT);
        back.setMinHeight(dp(56));
        back.setPadding(dp(16), dp(14), dp(16), dp(14));
        back.setOnClickListener(v -> moveTaskToBack(false));
        animateBtn(back, 0);
        header.addView(back);

        // CSS-style animated icon: float + glow pulse (scale/alpha
        // only, layout never moves). Respects reduced-motion.
        TextView icon = new TextView(this);
        icon.setText("⇅");
        icon.setTextColor(0xFF7DF9FF);
        icon.setTextSize(26);
        icon.setPadding(dp(6), 0, dp(2), 0);
        header.addView(icon);
        boolean reducedMotion = android.provider.Settings.Global.getFloat(
            getContentResolver(),
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        if (!reducedMotion) {
            android.animation.ObjectAnimator floatY =
                android.animation.ObjectAnimator.ofFloat(icon, "translationY", -dp(3), dp(3));
            floatY.setDuration(900);
            floatY.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            floatY.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            floatY.start();
            android.animation.ObjectAnimator glow =
                android.animation.ObjectAnimator.ofFloat(icon, "alpha", 0.55f, 1f);
            glow.setDuration(700);
            glow.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            glow.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            glow.start();
            android.animation.ObjectAnimator pop =
                android.animation.ObjectAnimator.ofFloat(icon, "scaleX", 1f, 1.25f);
            pop.setDuration(700);
            pop.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            pop.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pop.start();
            android.animation.ObjectAnimator popY =
                android.animation.ObjectAnimator.ofFloat(icon, "scaleY", 1f, 1.25f);
            popY.setDuration(700);
            popY.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            popY.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            popY.start();
        }

        TextView title = new TextView(this);
        title.setText("File Transfer");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setGravity(Gravity.CENTER);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

        Button close = new Button(this);
        close.setText("Close");
        close.setTextColor(0xFFFF8A80);
        close.setBackgroundColor(Color.TRANSPARENT);
        close.setMinHeight(dp(56));
        close.setPadding(dp(16), dp(14), dp(16), dp(14));
        close.setOnClickListener(v -> {
            Intent stop = new Intent(this, TransferService.class);
            stop.setAction(TransferService.ACTION_STOP);
            startService(stop);
            finish();
        });
        animateBtn(close, 2);
        header.addView(close);
        root.addView(header);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        // So the other device sees "Phone · Android · DexBrowser".
        s.setUserAgentString(s.getUserAgentString() + " DexBrowser/2.0.9");
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView w,
                    ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    startActivityForResult(params.createIntent(), 77);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        // targetSdk 36 forces edge-to-edge: without insets padding the
        // header (Back / Close) slides under the status bar and gets
        // cut off (owner screenshot 1 Jan 2027). Pad the root by the
        // system bars so the whole header stays visible.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.statusBars()
                    | WindowInsets.Type.navigationBars());
                top = bars.top; bottom = bars.bottom;
                left = bars.left; right = bars.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            v.setPadding(left, top + dp(6), right, bottom);
            return insets;
        });
        setContentView(root);
        root.requestApplyInsets();

        // Background-safe: foreground service + notification while open.
        Intent svc = new Intent(this, TransferService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
        else startService(svc);

        if (saved == null) web.loadUrl("https://dexterbots.eu.cc/transfer/");
        else web.restoreState(saved);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 77 && fileCallback != null) {
            Uri[] uris = null;
            if (res == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    uris = new Uri[n];
                    for (int i = 0; i < n; i++)
                        uris[i] = data.getClipData().getItemAt(i).getUri();
                } else if (data.getData() != null) {
                    uris = new Uri[]{data.getData()};
                }
            }
            fileCallback.onReceiveValue(uris);
            fileCallback = null;
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
    }

    @Override public void onBackPressed() {
        // Keep transfer running: go back to browser, don't kill screen.
        moveTaskToBack(false);
    }

    @Override protected void onDestroy() {
        if (web != null) {
            ViewGroup p = (ViewGroup) web.getParent();
            if (p != null) p.removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
