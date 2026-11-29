package com.ahmed.tvweb;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Translefy TV for Fire TV / Android TV.
 *
 * Start screen: choose "Translefy" (the website) or "Ads" (picture slideshow).
 *
 * Website remote control:
 *   D-pad move pointer · OK click · Back previous page (on the first page → start screen)
 *   Menu (≡) options · Play/Pause pointer on/off · ⏪/⏩ scroll a page
 *
 * Ads remote control:
 *   ◀ / ▶ previous / next picture · OK pause/resume · Menu (≡) ads settings · Back start screen
 */
public class MainActivity extends Activity {

    // ── Website opened by the "Translefy" button ──
    static final String DEFAULT_URL = "https://translefy.net/join";

    // ── Ads pictures: every picture in the "ads" folder of this GitHub repository ──
    static final String ADS_SOURCE =
            "https://api.github.com/repos/AhmedMAAlareqi/translefy-tv/contents/ads";

    private static final int[] SECONDS = {3, 5, 8, 10, 15, 20, 30, 45, 60};
    private static final String[] EFFECTS = {"mixed", "zoom", "slide", "fade"};
    private static final String[] EFFECT_NAMES = {"Mixed (random)", "Zoom & pan", "Slide", "Fade"};

    private static final String PREFS = "tvweb";
    private static final String KEY_URL = "url";
    private static final String KEY_DESKTOP = "desktop";
    private static final String KEY_ADS_SEC = "ads_sec";
    private static final String KEY_ADS_FX = "ads_fx";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0 Safari/537.36";

    private static final int MODE_HOME = 0, MODE_WEB = 1, MODE_ADS = 2;
    private int mode = MODE_HOME;

    private FrameLayout root;
    private WebView web;        // Translefy website
    private WebView adsWeb;     // slideshow
    private PointerView pointer;
    private View home;
    private View homeFirstButton;
    private boolean pointerMode = true;
    private boolean webLoaded = false;
    private long touchDownTime;

    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

    private SharedPreferences prefs;
    private float dp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        dp = getResources().getDisplayMetrics().density;

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        web = new WebView(this);
        setupWebView();
        root.addView(web, matchParent());

        adsWeb = new WebView(this);
        setupAdsWebView();
        root.addView(adsWeb, matchParent());

        pointer = new PointerView(this);
        root.addView(pointer, matchParent());

        home = buildHome();
        root.addView(home, matchParent());

        setContentView(root);
        hideSystemUi();
        showHome();
    }

    private static FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    // ───────────────────────── Screens ─────────────────────────

    private void showHome() {
        if (mode == MODE_ADS) adsWeb.loadUrl("about:blank");
        if (mode == MODE_WEB) {
            // stop any playing video/audio on the website
            web.evaluateJavascript("document.querySelectorAll('video,audio')"
                    + ".forEach(function(m){try{m.pause()}catch(e){}})", null);
            web.onPause();
        }
        mode = MODE_HOME;
        web.setVisibility(View.GONE);
        adsWeb.setVisibility(View.GONE);
        pointer.setVisibility(View.GONE);
        home.setVisibility(View.VISIBLE);
        homeFirstButton.requestFocus();
    }

    private void showWeb() {
        mode = MODE_WEB;
        home.setVisibility(View.GONE);
        adsWeb.setVisibility(View.GONE);
        web.setVisibility(View.VISIBLE);
        web.onResume();
        pointer.setVisibility(pointerMode ? View.VISIBLE : View.GONE);
        web.requestFocus();
        if (!webLoaded) {
            webLoaded = true;
            String url = homeUrl();
            if (url.isEmpty()) askForUrl();
            else web.loadUrl(url);
        }
    }

    private void showAds() {
        mode = MODE_ADS;
        home.setVisibility(View.GONE);
        web.setVisibility(View.GONE);
        pointer.setVisibility(View.GONE);
        adsWeb.setVisibility(View.VISIBLE);
        adsWeb.requestFocus();
        loadAds();
    }

    private void loadAds() {
        int sec = prefs.getInt(KEY_ADS_SEC, 8);
        String fx = prefs.getString(KEY_ADS_FX, "mixed");
        adsWeb.loadUrl("file:///android_asset/ads.html?sec=" + sec
                + "&effect=" + Uri.encode(fx) + "&src=" + Uri.encode(ADS_SOURCE));
    }

    // ───────────────────────── Start screen ─────────────────────────

    private View buildHome() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF0B3D91, 0xFF1976D2}));

        TextView title = new TextView(this);
        title.setText(getString(R.string.app_name));
        title.setTextColor(Color.WHITE);
        title.setTextSize(44);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        col.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Choose what to open");
        sub.setTextColor(0xCCFFFFFF);
        sub.setTextSize(20);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, (int) (6 * dp), 0, (int) (36 * dp));
        col.addView(sub);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        View bWeb = card("🌐", "Translefy", "Open translefy.net", v -> showWeb());
        View bAds = card("🖼", "Ads", "Picture slideshow", v -> showAds());
        row.addView(bWeb);
        row.addView(bAds);
        col.addView(row);
        homeFirstButton = bWeb;

        TextView settings = new TextView(this);
        settings.setText("⚙  Ads settings");
        settings.setTextSize(20);
        settings.setGravity(Gravity.CENTER);
        settings.setPadding((int) (28 * dp), (int) (12 * dp), (int) (28 * dp), (int) (12 * dp));
        styleFocusable(settings, 30);
        settings.setTextColor(focusColors());
        settings.setOnClickListener(v -> showAdsSettings());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (36 * dp);
        col.addView(settings, lp);

        return col;
    }

    private View card(String icon, String name, String desc, View.OnClickListener click) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        styleFocusable(c, 24);
        c.setOnClickListener(click);

        TextView i = new TextView(this);
        i.setText(icon);
        i.setTextSize(64);
        i.setGravity(Gravity.CENTER);
        c.addView(i);

        TextView n = new TextView(this);
        n.setText(name);
        n.setTextSize(32);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        n.setGravity(Gravity.CENTER);
        n.setDuplicateParentStateEnabled(true);
        n.setTextColor(focusColors());
        c.addView(n);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(18);
        d.setGravity(Gravity.CENTER);
        d.setDuplicateParentStateEnabled(true);
        d.setTextColor(focusColors());
        c.addView(d);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (300 * dp), (int) (220 * dp));
        lp.leftMargin = lp.rightMargin = (int) (24 * dp);
        c.setLayoutParams(lp);
        return c;
    }

    /** White when focused, translucent otherwise; grows slightly when focused. */
    private void styleFocusable(View v, int radiusDp) {
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(0x33FFFFFF);
        normal.setCornerRadius(radiusDp * dp);
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.WHITE);
        focused.setCornerRadius(radiusDp * dp);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, focused);
        bg.addState(new int[]{android.R.attr.state_pressed}, focused);
        bg.addState(new int[]{}, normal);
        v.setBackground(bg);
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.setClickable(true);
        v.setOnFocusChangeListener((view, has) ->
                view.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(150).start());
    }

    private static ColorStateList focusColors() {
        return new ColorStateList(
                new int[][]{{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}},
                new int[]{0xFF0B3D91, 0xFF0B3D91, Color.WHITE});
    }

    // ───────────────────────── Ads settings ─────────────────────────

    private void showAdsSettings() {
        int sec = prefs.getInt(KEY_ADS_SEC, 8);
        String fx = prefs.getString(KEY_ADS_FX, "mixed");
        String[] items = {
                "Time per picture:  " + sec + " seconds",
                "Movement:  " + EFFECT_NAMES[indexOf(EFFECTS, fx)],
                "Reload pictures now"
        };
        new AlertDialog.Builder(this)
                .setTitle("Ads settings")
                .setItems(items, (d, which) -> {
                    if (which == 0) chooseSeconds();
                    else if (which == 1) chooseEffect();
                    else if (mode == MODE_ADS) loadAds();
                    else Toast.makeText(this, "Pictures reload when you open Ads", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void chooseSeconds() {
        int sec = prefs.getInt(KEY_ADS_SEC, 8);
        String[] labels = new String[SECONDS.length];
        int checked = 2;
        for (int i = 0; i < SECONDS.length; i++) {
            labels[i] = SECONDS[i] + " seconds";
            if (SECONDS[i] == sec) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Time per picture")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    prefs.edit().putInt(KEY_ADS_SEC, SECONDS[which]).apply();
                    d.dismiss();
                    if (mode == MODE_ADS) loadAds();
                })
                .show();
    }

    private void chooseEffect() {
        String fx = prefs.getString(KEY_ADS_FX, "mixed");
        new AlertDialog.Builder(this)
                .setTitle("Movement")
                .setSingleChoiceItems(EFFECT_NAMES, indexOf(EFFECTS, fx), (d, which) -> {
                    prefs.edit().putString(KEY_ADS_FX, EFFECTS[which]).apply();
                    d.dismiss();
                    if (mode == MODE_ADS) loadAds();
                })
                .show();
    }

    private static int indexOf(String[] arr, String v) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(v)) return i;
        return 0;
    }

    // ───────────────────────── WebView setup ─────────────────────────

    private void baseSettings(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
            CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        }
        w.setFocusable(true);
        w.setFocusableInTouchMode(true);
        w.setBackgroundColor(Color.BLACK);
    }

    private void setupAdsWebView() {
        baseSettings(adsWeb);
        adsWeb.getSettings().setAllowFileAccess(true);
        adsWeb.setVerticalScrollBarEnabled(false);
        adsWeb.setHorizontalScrollBarEnabled(false);
        adsWeb.setWebViewClient(new WebViewClient());
    }

    private void setupWebView() {
        baseSettings(web);
        WebSettings s = web.getSettings();
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        CookieManager.getInstance().setAcceptCookie(true);
        applyDesktopMode();

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url.startsWith("http://") || url.startsWith("https://")) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullscreenView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                fullscreenView = view;
                fullscreenCallback = callback;
                root.addView(view, matchParent());
                pointer.setVisibility(View.GONE);
                hideSystemUi();
            }

            @Override
            public void onHideCustomView() {
                exitFullscreen();
            }
        });
    }

    private void exitFullscreen() {
        if (fullscreenView == null) return;
        root.removeView(fullscreenView);
        fullscreenView = null;
        if (fullscreenCallback != null) fullscreenCallback.onCustomViewHidden();
        fullscreenCallback = null;
        pointer.setVisibility(pointerMode && mode == MODE_WEB ? View.VISIBLE : View.GONE);
        hideSystemUi();
    }

    private void applyDesktopMode() {
        boolean desktop = prefs.getBoolean(KEY_DESKTOP, false);
        web.getSettings().setUserAgentString(desktop ? DESKTOP_UA : null);
    }

    private String homeUrl() {
        return prefs.getString(KEY_URL, DEFAULT_URL).trim();
    }

    // ───────────────────────── Remote control ─────────────────────────

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean up = e.getAction() == KeyEvent.ACTION_UP;

        if (fullscreenView != null) {
            if (code == KeyEvent.KEYCODE_BACK) {
                if (up) exitFullscreen();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        if (mode == MODE_HOME) {
            if (code == KeyEvent.KEYCODE_BACK) {
                if (up) finish();
                return true;
            }
            if (code == KeyEvent.KEYCODE_MENU) {
                if (up) showAdsSettings();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        if (mode == MODE_ADS) {
            switch (code) {
                case KeyEvent.KEYCODE_BACK:
                    if (up) showHome();
                    return true;
                case KeyEvent.KEYCODE_MENU:
                    if (up) showAdsSettings();
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    if (down) adsJs("next()");
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_MEDIA_REWIND:
                    if (down) adsJs("prev()");
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    if (up) adsJs("togglePause()");
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    return true;
            }
            return super.dispatchKeyEvent(e);
        }

        // MODE_WEB
        switch (code) {
            case KeyEvent.KEYCODE_BACK:
                if (up) {
                    if (web.canGoBack()) web.goBack();
                    else showHome();
                }
                return true;
            case KeyEvent.KEYCODE_MENU:
                if (up) showWebMenu();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (up) togglePointer();
                return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (down) scrollPage(0, (int) (root.getHeight() * 0.8f));
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (down) scrollPage(0, -(int) (root.getHeight() * 0.8f));
                return true;
        }

        if (pointerMode) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (down) movePointer(code, e.getRepeatCount());
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (down && e.getRepeatCount() == 0) sendTouch(MotionEvent.ACTION_DOWN);
                    else if (up) sendTouch(MotionEvent.ACTION_UP);
                    return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    private void adsJs(String call) {
        if (Build.VERSION.SDK_INT >= 19) {
            adsWeb.evaluateJavascript("if(typeof " + call.replace("()", "") + "==='function')" + call, null);
        }
    }

    private void movePointer(int code, int repeat) {
        float step = (10 + Math.min(repeat, 25) * 2.5f) * dp;   // accelerates while held
        float dx = 0, dy = 0;
        if (code == KeyEvent.KEYCODE_DPAD_UP) dy = -step;
        if (code == KeyEvent.KEYCODE_DPAD_DOWN) dy = step;
        if (code == KeyEvent.KEYCODE_DPAD_LEFT) dx = -step;
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT) dx = step;

        float w = root.getWidth(), h = root.getHeight();
        float margin = 6 * dp;
        float nx = pointer.x + dx, ny = pointer.y + dy;
        int sx = 0, sy = 0;
        if (nx < margin) { sx = (int) (nx - margin); nx = margin; }
        if (nx > w - margin) { sx = (int) (nx - (w - margin)); nx = w - margin; }
        if (ny < margin) { sy = (int) (ny - margin); ny = margin; }
        if (ny > h - margin) { sy = (int) (ny - (h - margin)); ny = h - margin; }
        pointer.moveTo(nx, ny);
        if (sx != 0 || sy != 0) scrollPage(sx, sy);
    }

    /** Scrolls the scrollable element under the pointer (or the whole page). Values in screen px. */
    private void scrollPage(int dxPx, int dyPx) {
        float scale = web.getScale();
        if (scale <= 0) scale = dp;
        int x = (int) (pointer.x / scale), y = (int) (pointer.y / scale);
        int dx = (int) (dxPx / scale), dy = (int) (dyPx / scale);
        String js = "(function(x,y,dx,dy){"
                + "var el=document.elementFromPoint(x,y);"
                + "while(el&&el!==document.body&&el!==document.documentElement){"
                + "var s=getComputedStyle(el);"
                + "if((dy&&el.scrollHeight>el.clientHeight&&/(auto|scroll)/.test(s.overflowY))||"
                + "(dx&&el.scrollWidth>el.clientWidth&&/(auto|scroll)/.test(s.overflowX))){"
                + "el.scrollTop+=dy;el.scrollLeft+=dx;return;}"
                + "el=el.parentElement;}"
                + "window.scrollBy(dx,dy);"
                + "})(" + x + "," + y + "," + dx + "," + dy + ")";
        if (Build.VERSION.SDK_INT >= 19) web.evaluateJavascript(js, null);
        else web.scrollBy(dxPx, dyPx);
    }

    private void sendTouch(int action) {
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) {
            touchDownTime = now;
            web.requestFocus();
        }
        MotionEvent ev = MotionEvent.obtain(touchDownTime, now, action, pointer.x, pointer.y, 0);
        ev.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        web.dispatchTouchEvent(ev);
        ev.recycle();
        pointer.setPressed(action == MotionEvent.ACTION_DOWN);
    }

    private void togglePointer() {
        pointerMode = !pointerMode;
        pointer.setVisibility(pointerMode && mode == MODE_WEB ? View.VISIBLE : View.GONE);
        if (!pointerMode) web.requestFocus();
        Toast.makeText(this, pointerMode ? "Pointer on" : "Pointer off (D-pad moves focus)",
                Toast.LENGTH_SHORT).show();
    }

    // ───────────────────────── Website menu ─────────────────────────

    private void showWebMenu() {
        final boolean desktop = prefs.getBoolean(KEY_DESKTOP, false);
        String[] items = {
                "Start screen",
                "Reload",
                "Go to home page",
                desktop ? "Use TV/mobile site" : "Use desktop site",
                pointerMode ? "Turn pointer off" : "Turn pointer on",
                "Change website",
                "Exit"
        };
        new AlertDialog.Builder(this)
                .setTitle(web.getUrl() != null ? web.getUrl() : getString(R.string.app_name))
                .setItems(items, (dialog, which) -> {
                    switch (which) {
                        case 0: showHome(); break;
                        case 1: web.reload(); break;
                        case 2: web.loadUrl(homeUrl().isEmpty() ? DEFAULT_URL : homeUrl()); break;
                        case 3:
                            prefs.edit().putBoolean(KEY_DESKTOP, !desktop).apply();
                            applyDesktopMode();
                            web.reload();
                            break;
                        case 4: togglePointer(); break;
                        case 5: askForUrl(); break;
                        case 6: finish(); break;
                    }
                })
                .show();
    }

    private void askForUrl() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        input.setHint("example.com");
        input.setText(homeUrl());
        input.setSelectAllOnFocus(true);
        int pad = (int) (20 * dp);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);

        new AlertDialog.Builder(this)
                .setTitle("Website address")
                .setView(box)
                .setPositiveButton("Open", (d, w) -> {
                    String url = normalize(input.getText().toString());
                    if (url.isEmpty()) return;
                    prefs.edit().putString(KEY_URL, url).apply();
                    web.loadUrl(url);
                })
                .setNegativeButton("Cancel", null)
                .show();
        input.requestFocus();
    }

    private static String normalize(String s) {
        s = s.trim();
        if (s.isEmpty()) return s;
        if (!s.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) s = "https://" + s;
        return s;
    }

    // ───────────────────────── Lifecycle ─────────────────────────

    private void hideSystemUi() {
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mode == MODE_WEB) web.onResume();
        adsWeb.onResume();
    }

    @Override
    protected void onPause() {
        web.onPause();
        adsWeb.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        root.removeAllViews();
        web.destroy();
        adsWeb.destroy();
        super.onDestroy();
    }

    // ───────────────────────── On-screen pointer ─────────────────────────

    static class PointerView extends View {
        float x = -1, y = -1;
        private boolean pressed;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow = new Path();
        private final float d;

        PointerView(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(1.5f * d);
            stroke.setColor(Color.BLACK);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            setFocusable(false);
            setClickable(false);
        }

        void moveTo(float nx, float ny) {
            x = nx;
            y = ny;
            invalidate();
        }

        @Override
        public void setPressed(boolean p) {
            pressed = p;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (x < 0) { x = w / 2f; y = h / 2f; }
            else { x = Math.min(x, w); y = Math.min(y, h); }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return false;
        }

        @Override
        protected void onDraw(Canvas c) {
            float s = 1.6f * d;
            arrow.reset();
            arrow.moveTo(x, y);
            arrow.lineTo(x, y + 17 * s);
            arrow.lineTo(x + 4.5f * s, y + 13 * s);
            arrow.lineTo(x + 7.5f * s, y + 19.5f * s);
            arrow.lineTo(x + 10 * s, y + 18.3f * s);
            arrow.lineTo(x + 7 * s, y + 12 * s);
            arrow.lineTo(x + 12.5f * s, y + 12 * s);
            arrow.close();
            fill.setColor(pressed ? Color.rgb(255, 193, 7) : Color.WHITE);
            c.drawPath(arrow, fill);
            c.drawPath(arrow, stroke);
        }
    }
}
