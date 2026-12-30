package com.hometv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.UiModeManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Choreographer;
import android.view.ViewConfiguration;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.WebViewCompat;
import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.ScriptHandler;
import androidx.webkit.WebViewFeature;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * 집TV 브라우저: 홈은 집TV, 주소창으로 어떤 사이트든 여는 개인용 웹 브라우저.
 * TV에서는 리모컨 방향키로 움직이는 마우스 커서를, 폰에서는 터치를 쓴다.
 */
public class MainActivity extends Activity {
    private static final String PREFS = "hometv";
    private static final String KEY_HOME = "server_url";
    private static final String KEY_BOOKMARKS = "bookmarks";
    private JavaScriptReplyProxy bookmarkReply;
    private boolean bookmarkBridgeInstalled;
    private static final String KEY_DESKTOP = "desktop_mode";
    private static final String KEY_AUTOFS = "auto_fullscreen";
    private static final String KEY_ADBLOCK = "adblock";
    private static final String KEY_TLS_SPLIT = "tls_split_test";
    private TlsSplitProxy tlsSplitProxy;
    private boolean proxyChanging;
    private ScriptHandler viewportHandler;
    private String viewportScript = "";
    /** 집TV 운영 주소(Vercel). 집 밖·PC가 꺼져 있어도 접속된다. */
    private static final String DEFAULT_HOME = "https://hometv-kappa.vercel.app/";
    /** 예전 기본값(집 PC 서버). 이 값으로 저장된 기기는 운영 주소로 옮긴다. */
    private static final String OLD_LAN_HOME = "http://172.30.1.46:4317/";

    private SharedPreferences prefs;
    private FrameLayout root;
    private LinearLayout chrome;
    private LinearLayout toolbar;
    private EditText address;
    private ProgressBar progress;
    private FrameLayout holder;
    private WebView web;
    private View cursor;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private String defaultUserAgent;
    private Updater updater;

    private boolean tv;
    private boolean cursorOn;
    /** 리모컨 방식: 끔(집TV 홈·폰) / 자동 이동(링크·버튼 사이 이동) / 커서. */
    private static final int NAV_OFF = 0, NAV_FOCUS = 1, NAV_CURSOR = 2;
    private int nav = NAV_OFF;
    // 자동 이동 중 플레이어(iframe) 때문에 잠깐 커서로 바뀐 경우: 뒤로 = 자동 이동으로 복귀
    private boolean cursorFromFocus;
    private boolean pageEditing;
    private boolean backLongPressed;
    private String navScript = "";
    private float cx, cy;
    private final CursorMotion cursorMotion = new CursorMotion();
    private boolean cursorFramePosted;
    private long cursorScrollAt;
    private final Choreographer.FrameCallback cursorFrame = this::advanceCursor;

    private long touchDownTime;
    private int navBeforeCustom;
    private boolean externalCustom, chromeBeforeCustom;
    private boolean touchActive;
    private View touchTarget;
    private int pageGeneration;
    private int confirmKey = -1;
    private int confirmNav;
    private boolean confirmHeld;
    private String confirmUrl;
    private CursorTap pendingCursorTap, confirmDoubleTap;
    private float confirmX, confirmY;
    private final class CursorTap {
        final float x, y;
        final int width, height, generation;
        final String url;
        final long releasedAt;
        boolean probed, secondDown, expanding;
        String target;
        CursorTap second;
        final Runnable click;
        CursorTap(float x, float y) {
            this.x = x; this.y = y;
            width = web.getWidth(); height = web.getHeight();
            generation = pageGeneration;
            url = String.valueOf(web.getUrl());
            releasedAt = SystemClock.uptimeMillis();
            click = () -> finishCursorTap(this);
        }
    }
    private final Runnable confirmLongPress = this::expandConfirmedPlayer;

    private void expandConfirmedPlayer() {
        if (confirmKey == -1 || customView != null || pseudoFs || !web.hasFocus()
                || !String.valueOf(web.getUrl()).equals(confirmUrl)) return;
        clearCursorTap();
        confirmHeld = true;
        String call = "window.__homeTvFs.onAt(" + (cx / Math.max(1, web.getWidth())) + ","
                + (cy / Math.max(1, web.getHeight())) + "," + (confirmNav == NAV_FOCUS) + ")";
        enterPseudoFs(confirmUrl, call);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        adblock = new AdBlock(this);
        adblock.load();
        tv = isTv();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);
        root.addView(chrome, match());

        buildToolbar();
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(0xFFE45A3C));
        chrome.addView(progress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        holder = new FrameLayout(this);
        web = new WebView(this);
        holder.addView(web, match());
        cursor = buildCursor();
        holder.addView(cursor, new FrameLayout.LayoutParams(dp(22), dp(22)));
        chrome.addView(holder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        setupWebView();
        hideSystemBars();
        holder.post(() -> { cx = holder.getWidth() / 2f; cy = holder.getHeight() / 2f; placeCursor(); });

        // 처음 실행이거나 예전 기본값(집 PC 서버)을 쓰던 기기는 운영 주소로 맞춘다.
        // 직접 다른 주소를 넣은 경우는 그대로 둔다(메뉴 → 집TV 홈 주소 변경).
        String home = prefs.getString(KEY_HOME, null);
        if (home == null || home.equals(OLD_LAN_HOME)) {
            home = DEFAULT_HOME;
            prefs.edit().putString(KEY_HOME, home).apply();
        }
        configureViewport();
        final String initialHome = home;
        Runnable loadInitialPage = () -> {
            if (savedInstanceState == null || web.restoreState(savedInstanceState) == null)
                web.loadUrl(initialHome);
        };
        if (prefs.getBoolean(KEY_TLS_SPLIT, false)) applyTlsSplit(true, loadInitialPage);
        else loadInitialPage.run();
        web.requestFocus();

        updater = new Updater(this);
        if (Updater.ACTION_INSTALL_STATUS.equals(getIntent().getAction())) updater.onInstallStatus(getIntent());
        else root.postDelayed(() -> updater.check(false), 3000);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (Updater.ACTION_INSTALL_STATUS.equals(intent.getAction())) updater.onInstallStatus(intent);
    }

    // ---------- 화면 구성 ----------

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private StateListDrawable focusBackground(float radius) {
        GradientDrawable on = new GradientDrawable();
        on.setColor(0xFFF1F1F4);
        on.setCornerRadius(dp(radius));
        GradientDrawable off = new GradientDrawable();
        off.setColor(Color.TRANSPARENT);
        off.setCornerRadius(dp(radius));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{}, off);
        return s;
    }

    private TextView toolButton(String label, String description, View.OnClickListener click) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setContentDescription(description);
        b.setTextSize(20);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(new ColorStateList(
                new int[][]{{android.R.attr.state_focused}, {}},
                new int[]{0xFF15161C, 0xFFE4E5EA}));
        b.setBackground(focusBackground(22));
        b.setFocusable(true);
        b.setClickable(true);
        b.setOnClickListener(click);
        b.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN) {
                web.requestFocus();
                return true;
            }
            return false;
        });
        toolbar.addView(b, new LinearLayout.LayoutParams(dp(46), dp(44)));
        return b;
    }

    private void buildToolbar() {
        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(8), dp(6), dp(8), dp(6));
        toolbar.setBackgroundColor(0xFF16171D);

        toolButton("‹", "뒤로", v -> { if (web.canGoBack()) web.goBack(); });
        toolButton("›", "앞으로", v -> { if (web.canGoForward()) web.goForward(); });
        toolButton("⟳", "새로고침", v -> web.reload());
        toolButton("⌂", "집TV 홈", v -> goHome());

        address = new EditText(this);
        address.setSingleLine(true);
        address.setTextSize(15);
        address.setTextColor(0xFFF1F1F4);
        address.setHintTextColor(0xFF7D808C);
        address.setHint("주소 또는 검색어 입력");
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setSelectAllOnFocus(true);
        address.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable field = new GradientDrawable();
        field.setColor(0xFF262832);
        field.setCornerRadius(dp(22));
        GradientDrawable fieldFocus = new GradientDrawable();
        fieldFocus.setColor(0xFF30323D);
        fieldFocus.setCornerRadius(dp(22));
        fieldFocus.setStroke(dp(2), Color.WHITE);
        StateListDrawable fieldBg = new StateListDrawable();
        fieldBg.addState(new int[]{android.R.attr.state_focused}, fieldFocus);
        fieldBg.addState(new int[]{}, field);
        address.setBackground(fieldBg);
        address.setOnFocusChangeListener((v, has) -> { if (has) address.post(address::selectAll); });
        address.setOnEditorActionListener((v, actionId, e) -> {
            boolean go = actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE
                    || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER && e.getAction() == KeyEvent.ACTION_DOWN);
            if (go) { openInput(address.getText().toString()); return true; }
            return false;
        });
        address.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN) {
                web.requestFocus();
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        lp.setMargins(dp(8), 0, dp(8), 0);
        toolbar.addView(address, lp);

        toolButton("☆", "즐겨찾기", v -> showBookmarks());
        toolButton("☰", "메뉴", v -> showMenu());
        chrome.addView(toolbar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private View buildCursor() {
        View c = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(0x66FFFFFF);
        dot.setStroke(dp(3), 0xFFE45A3C);
        c.setBackground(dot);
        c.setElevation(dp(8));
        c.setVisibility(View.GONE);
        return c;
    }

    // ---------- 웹뷰 ----------

    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        // TV confirm double presses control the player, rather than WebView page zoom.
        s.setSupportZoom(!tv);
        s.setBuiltInZoomControls(!tv);
        s.setDisplayZoomControls(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        // 일반 브라우저처럼 사용자가 누르지 않은 새 창(자동 팝업)은 열지 않는다.
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(true);
        defaultUserAgent = s.getUserAgentString();
        applyUserAgent();

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, true);

        web.setBackgroundColor(Color.BLACK);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri target = request.getUrl();
                String scheme = target.getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    // 광고 스크립트가 화면을 광고 페이지로 넘기는 것을 막는다(집TV 화면은 제외).
                    // 화면 이동은 광고 도메인 목록으로만 판단한다(주소 패턴 규칙은 이미지·스크립트용이라 페이지 이동에 쓰면 오차단될 수 있다).
                    if (adBlocking() && !isHome(target.toString()) && adblock.blocked(target.getHost())) {
                        adBlockedToast();
                        return true;
                    }
                    return false;
                }
                // 누르지 않았는데 다른 앱(마켓 등)을 여는 광고는 무시한다.
                if (adBlocking() && !request.hasGesture()) return true;
                // intent://, market:// 등은 설치된 앱으로 넘기고, 없으면 무시한다.
                try {
                    Intent intent = "intent".equals(scheme)
                            ? Intent.parseUri(target.toString(), Intent.URI_INTENT_SCHEME)
                            : new Intent(Intent.ACTION_VIEW, target);
                    intent.addCategory(Intent.CATEGORY_BROWSABLE);
                    intent.setComponent(null);
                    startActivity(intent);
                } catch (Exception ignored) {
                    // 처리할 앱이 없으면 그대로 둔다.
                }
                return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                // 광고 서버로 가는 이미지·스크립트·iframe 요청을 빈 응답으로 막는다(WebView 요청 스레드).
                if (request.isForMainFrame() || !adBlocking() || pageIsHome) return null;
                Uri u = request.getUrl();
                if (!adblock.blockedRequest(u.toString(), u.getHost(), pageHost)) return null;
                blockedCount++;
                return new WebResourceResponse("text/plain", "utf-8", 204, "No Content",
                        java.util.Collections.emptyMap(), new java.io.ByteArrayInputStream(new byte[0]));
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                // 집TV 웹이 #watch(시청 화면)로 바뀌면 툴바를 숨겨 전체화면으로 본다.
                updateWatchMode(url);
                pageHost = Uri.parse(String.valueOf(url)).getHost();
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                bookmarkReply = null;
                pageGeneration++;
                cancelRemoteInput();
                exitFullscreen();
                pseudoFs = false;
                barsHidden = false;
                pageIsHome = isHome(url);
                pageHost = Uri.parse(String.valueOf(url)).getHost();
                mediaFrames.clear();
                playbackFrames.clear();
                playingTicks = 0;
                fsDoneUrl = "";
                if (chromeAutoHidden) showChrome();
                updateWatchMode(url);
                if (!address.hasFocus()) address.setText(url);
                pageEditing = false;
                setNav(tv && !isHome(url) ? NAV_CURSOR : NAV_OFF); // 외부 사이트는 커서(포인터) 모드로 시작
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (!address.hasFocus()) address.setText(url);
                if (!barsInAllFrames && !barsScript.isEmpty()) web.evaluateJavascript(barsScript, null);
                if (tv && !liteInAllFrames && !liteScript.isEmpty()) web.evaluateJavascript(liteScript, null);
                if (!adsInAllFrames && !adScript.isEmpty() && adBlocking() && !isHome(url)) web.evaluateJavascript(adScript, null);
                if (tv && !isHome(url)) web.evaluateJavascript(viewportScript, null);
                injectNav();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame()) return;
                String failedUrl = request.getUrl().toString();
                if (isHome(failedUrl)) showHomeError(String.valueOf(error.getDescription()));
                else if (error.getErrorCode() != ERROR_UNSUPPORTED_SCHEME) {
                    showPageError(failedUrl, error.getErrorCode(), String.valueOf(error.getDescription()));
                }
            }
        });

        try (java.io.InputStream in = getAssets().open("tvnav.js")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            navScript = out.toString("UTF-8");
        } catch (Exception e) {
            navScript = "";
        }
        liteScript = tv ? readAsset("tv-lite.js") : "";
        if (!liteScript.isEmpty() && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try {
                WebViewCompat.addDocumentStartJavaScript(web, liteScript, java.util.Collections.singleton("*"));
                liteInAllFrames = true;
            } catch (Exception ignored) { }
        }
        fsScript = readAsset("autofs.js");
        barsScript = readAsset("hidebars.js");
        // 전체화면 중 플레이어 조작 막대 숨김 스크립트를 모든 프레임에 넣는다(지원하는 WebView 만, 아니면 맨 위 프레임만).
        if (!barsScript.isEmpty() && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try {
                WebViewCompat.addDocumentStartJavaScript(web, barsScript, java.util.Collections.singleton("*"));
                barsInAllFrames = true;
            } catch (Exception ignored) {
            }
        }
        adScript = readAsset("adblock.js");
        if (!adScript.isEmpty() && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try {
                WebViewCompat.addDocumentStartJavaScript(web, adScript, java.util.Collections.singleton("*"));
                adsInAllFrames = true;
            } catch (Exception ignored) {
            }
        }
        // 페이지 스크립트가 앱에 알려 주는 통로. 위험한 기능은 넣지 않는다(입력 상태·가장자리·커서 전환만).
        web.addJavascriptInterface(new NavBridge(), "HomeTVNative");
        configureBookmarkBridge();

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int p) {
                progress.setProgress(p);
                if (toolbar.getVisibility() == View.VISIBLE) progress.setVisibility(p >= 100 ? View.INVISIBLE : View.VISIBLE);
                if (p >= 70) injectNav();
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                if (!isUserGesture) return false; // 자동 팝업 차단
                // 사용자가 누른 새 창 링크는 현재 화면에서 연다.
                WebView temp = new WebView(MainActivity.this);
                temp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                        // 클릭할 때 뜨는 광고 새 창(팝언더)은 열지 않는다.
                        if (!popupAllowed(r.getUrl())) adBlockedToast();
                        else web.loadUrl(r.getUrl().toString());
                        v.destroy();
                        return true;
                    }
                });
                ((WebView.WebViewTransport) resultMsg.obj).setWebView(temp);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) { callback.onCustomViewHidden(); return; }
                cancelRemoteInput();
                externalCustom = tv && !isHome(String.valueOf(web.getUrl()));
                navBeforeCustom = nav;
                chromeBeforeCustom = chromeAutoHidden;
                customView = view;
                customCallback = callback;
                root.addView(view, match());
                if (externalCustom) {
                    holder.removeView(cursor);
                    root.addView(cursor, new FrameLayout.LayoutParams(dp(22), dp(22)));
                    setNav(NAV_CURSOR);
                    cx = root.getWidth() / 2f;
                    cy = root.getHeight() / 2f;
                    placeCursor();
                    cursor.setAlpha(1f);
                    lastKeyAt = SystemClock.uptimeMillis();
                    view.requestFocus();
                }
                chrome.setVisibility(View.GONE);
                hideSystemBars();
            }

            @Override
            public void onHideCustomView() {
                exitFullscreen();
            }
        });
    }

    private void configureViewport() {
        if (!tv) return;
        viewportScript = "(function(){if(window.top!==window||location.host==="
                + JSONObject.quote(Uri.parse(home()).getEncodedAuthority()) + ")return;"
                + readAsset("tv-viewport.js") + "})();";
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            if (viewportHandler != null) viewportHandler.remove();
            viewportHandler = WebViewCompat.addDocumentStartJavaScript(web, viewportScript,
                    java.util.Collections.singleton("*"));
        }
    }

    private void applyUserAgent() {
        boolean desktop = prefs.getBoolean(KEY_DESKTOP, false);
        String ua = desktop
                ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
                : defaultUserAgent + (tv ? " HomeTVApp/1.1 AndroidTV" : " HomeTVApp/1.1");
        web.getSettings().setUserAgentString(ua);
    }

    // 집TV 시청 화면(#watch, #watch-panel)에서는 주소창·툴바·진행 막대를 숨긴다. 목록으로 돌아오면 다시 보인다.
    private void updateWatchMode(String url) {
        Uri u = Uri.parse(String.valueOf(url));
        String fragment = u.getFragment();
        boolean watching = isHome(String.valueOf(url)) && fragment != null && fragment.startsWith("watch");
        int visibility = watching ? View.GONE : View.VISIBLE;
        if (toolbar.getVisibility() == visibility) return;
        toolbar.setVisibility(visibility);
        progress.setVisibility(visibility);
        if (watching) {
            hideKeyboard();
            web.requestFocus();
            hideSystemBars();
        }
    }

    private void exitFullscreen() {
        if (customView == null) return;
        cancelRemoteInput();
        root.removeView(customView);
        if (externalCustom) {
            root.removeView(cursor);
            holder.addView(cursor, new FrameLayout.LayoutParams(dp(22), dp(22)));
            setNav(navBeforeCustom);
        }
        customView = null;
        chrome.setVisibility(View.VISIBLE);
        if (externalCustom) {
            if (chromeBeforeCustom) hideChrome(); else showChrome();
        }
        externalCustom = false;
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
        web.requestFocus();
        hideSystemBars();
    }

    // ---------- 주소 / 홈 ----------

    private String home() {
        return prefs.getString(KEY_HOME, DEFAULT_HOME);
    }

    private boolean isHome(String url) {
        Uri h = Uri.parse(home()), u = Uri.parse(url);
        return h.getHost() != null && h.getHost().equalsIgnoreCase(u.getHost()) && h.getPort() == u.getPort();
    }

    private void goHome() {
        web.loadUrl(home());
        web.requestFocus();
    }

    private void openInput(String input) {
        String text = input.trim();
        if (text.isEmpty()) return;
        String url;
        if (text.matches("(?i)^https?://.*")) {
            url = text;
        } else if (!text.contains(" ") && (text.contains(".") || text.startsWith("localhost")) ) {
            url = (text.matches("^[0-9.]+(:\\d+)?(/.*)?$") ? "http://" : "https://") + text;
        } else {
            try {
                url = "https://www.google.com/search?q=" + URLEncoder.encode(text, "UTF-8");
            } catch (Exception e) {
                return;
            }
        }
        hideKeyboard();
        web.loadUrl(url);
        web.requestFocus();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(address.getWindowToken(), 0);
    }

    private static String normalizeHome(String input) {
        String url = input.trim();
        if (url.isEmpty()) return null;
        if (!url.matches("(?i)^https?://.*")) url = "http://" + url;
        Uri uri = Uri.parse(url);
        if (uri.getHost() == null || uri.getHost().isEmpty()) return null;
        if (uri.getPath() == null || uri.getPath().isEmpty()) url += "/";
        return url;
    }

    private void showHomeDialog(boolean firstRun) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setText(home());
        field.setSelectAllOnFocus(true);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(10), dp(20), 0);
        box.addView(field);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("집TV 홈 주소")
                .setMessage("⌂ 버튼을 누르면 열리는 집TV 주소입니다.\n기본) https://hometv-kappa.vercel.app\n집 PC 서버) http://172.30.1.46:4317")
                .setView(box)
                .setPositiveButton("저장", (d, w) -> {
                    String url = normalizeHome(field.getText().toString());
                    if (url == null) {
                        Toast.makeText(this, "주소를 확인해 주세요.", Toast.LENGTH_LONG).show();
                        showHomeDialog(firstRun);
                        return;
                    }
                    prefs.edit().putString(KEY_HOME, url).apply();
                    configureViewport();
                    configureBookmarkBridge();
                    goHome();
                });
        if (firstRun) b.setCancelable(false).setNegativeButton("종료", (d, w) -> finish());
        else b.setNegativeButton("취소", null);
        AlertDialog dialog = b.create();
        if (tv) {
            // TV: 키보드를 바로 띄우지 않고 '저장'에 포커스. 주소를 고치려면 위로 가서 확인.
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus());
        }
        dialog.show();
    }

    // 외부 사이트가 열리지 않으면 WebView 기본 오류 화면(안드로이드 그림) 위에 이유와 다음 행동을 안내한다.
    private AlertDialog pageErrorDialog;

    private void showPageError(String url, int code, String detail) {
        if (isFinishing()) return;
        if (pageErrorDialog != null && pageErrorDialog.isShowing()) pageErrorDialog.dismiss();
        String reason;
        switch (code) {
            case WebViewClient.ERROR_HOST_LOOKUP:
                reason = "사이트 주소를 찾지 못했어요. 주소가 바뀌었거나 사라진 사이트일 수 있어요.";
                break;
            case WebViewClient.ERROR_TIMEOUT:
                reason = "사이트가 응답하지 않아요. 잠시 후 다시 시도해 주세요.";
                break;
            case WebViewClient.ERROR_FAILED_SSL_HANDSHAKE:
            case WebViewClient.ERROR_CONNECT:
            case WebViewClient.ERROR_IO:
            case WebViewClient.ERROR_UNKNOWN:
                reason = "사이트와 연결이 끊겼어요. 인터넷 회선(통신사)에서 접속이 막힌 사이트이거나 사이트 서버에 문제가 있을 수 있어요. "
                        + "이 오류만으로 원인을 확정할 수는 없어요. 메뉴의 TLS 분할 시험을 켜거나 꺼서 비교할 수 있어요.";
                break;
            default:
                reason = "사이트를 열지 못했어요. 인터넷 연결을 확인하거나 잠시 후 다시 시도해 주세요.";
        }
        String host = Uri.parse(url).getHost();
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle((host != null ? host : "이 사이트") + "에 연결할 수 없어요")
                .setMessage(reason + "\n\n오류: " + detail)
                .setPositiveButton("다시 시도", (d, w) -> web.reload())
                .setNegativeButton("집TV 홈", (d, w) -> goHome());
        if (web.canGoBack()) b.setNeutralButton("뒤로", (d, w) -> { web.goBack(); web.requestFocus(); });
        AlertDialog dialog = b.create();
        if (tv) dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus());
        pageErrorDialog = dialog;
        dialog.show();
    }

    private void showHomeError(String detail) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle("집TV에 연결할 수 없어요")
                .setMessage("인터넷 연결을 확인해 주세요. 집 PC 서버 주소를 쓰는 경우 PC가 켜져 있고 같은 와이파이여야 해요.\n\n주소: " + home() + "\n오류: " + detail)
                .setPositiveButton("다시 시도", (d, w) -> web.reload())
                .setNeutralButton("홈 주소 변경", (d, w) -> showHomeDialog(false))
                .setNegativeButton("닫기", null)
                .show();
    }

    // ---------- 즐겨찾기 ----------

    // Only the configured home's top-level document may read or remove bookmarks.
    // The general NavBridge is visible to external frames, so do not expose data there.
    private void configureBookmarkBridge() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return;
        bookmarkReply = null;
        if (bookmarkBridgeInstalled) WebViewCompat.removeWebMessageListener(web, "HomeTVBookmarks");
        Uri h = Uri.parse(home());
        String origin = h.getScheme() + "://" + h.getEncodedAuthority();
        WebViewCompat.addWebMessageListener(web, "HomeTVBookmarks", java.util.Collections.singleton(origin),
                (view, message, sourceOrigin, isMainFrame, reply) -> {
                    if (!isMainFrame || !bookmarkOriginAllowed(sourceOrigin) || !bookmarkOriginAllowed(Uri.parse(String.valueOf(web.getUrl())))) return;
                    try {
                        JSONObject request = new JSONObject(message.getData());
                        String type = request.optString("type");
                        if (!type.equals("list") && !type.equals("remove")) return;
                        bookmarkReply = reply;
                        if (type.equals("remove")) {
                            String url = request.optString("url");
                            List<String[]> list = bookmarks();
                            list.removeIf(b -> b[1].equals(url));
                            saveBookmarks(list);
                        } else publishBookmarks();
                    } catch (org.json.JSONException | IllegalArgumentException ignored) {
                        // A malformed page message must not change stored bookmarks.
                    }
                });
        bookmarkBridgeInstalled = true;
    }

    private boolean bookmarkOriginAllowed(Uri u) {
        Uri h = Uri.parse(home());
        int hp = h.getPort() < 0 ? ("https".equals(h.getScheme()) ? 443 : 80) : h.getPort();
        int up = u.getPort() < 0 ? ("https".equals(u.getScheme()) ? 443 : 80) : u.getPort();
        return h.getScheme() != null && h.getScheme().equalsIgnoreCase(u.getScheme())
                && h.getHost() != null && h.getHost().equalsIgnoreCase(u.getHost()) && hp == up;
    }

    private void publishBookmarks() {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            if (bookmarkReply != null && bookmarkOriginAllowed(Uri.parse(String.valueOf(web.getUrl()))))
                bookmarkReply.postMessage(prefs.getString(KEY_BOOKMARKS, "[]"));
        }
    }

    private List<String[]> bookmarks() {
        List<String[]> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString(KEY_BOOKMARKS, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                list.add(new String[]{o.getString("title"), o.getString("url")});
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private void saveBookmarks(List<String[]> list) {
        JSONArray a = new JSONArray();
        try {
            for (String[] b : list) a.put(new JSONObject().put("title", b[0]).put("url", b[1]));
        } catch (Exception ignored) {
        }
        prefs.edit().putString(KEY_BOOKMARKS, a.toString()).apply();
        publishBookmarks();
    }

    private void addBookmark() {
        String url = web.getUrl();
        if (url == null) return;
        String title = web.getTitle() == null || web.getTitle().isEmpty() ? url : web.getTitle();
        List<String[]> list = bookmarks();
        for (String[] b : list) if (b[1].equals(url)) {
            Toast.makeText(this, "이미 즐겨찾기에 있어요.", Toast.LENGTH_SHORT).show();
            return;
        }
        list.add(0, new String[]{title, url});
        saveBookmarks(list);
        Toast.makeText(this, "즐겨찾기에 추가했어요.", Toast.LENGTH_SHORT).show();
    }

    private void showBookmarks() {
        List<String[]> list = bookmarks();
        List<String> names = new ArrayList<>();
        names.add("＋ 이 페이지 추가");
        for (String[] b : list) names.add(b[0]);
        new AlertDialog.Builder(this)
                .setTitle("즐겨찾기")
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    if (which == 0) addBookmark();
                    else { web.loadUrl(list.get(which - 1)[1]); web.requestFocus(); }
                })
                .setNeutralButton("삭제", (d, w) -> showDeleteBookmarks())
                .setNegativeButton("닫기", null)
                .show();
    }

    private void showDeleteBookmarks() {
        List<String[]> list = bookmarks();
        if (list.isEmpty()) return;
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i)[0];
        new AlertDialog.Builder(this)
                .setTitle("삭제할 즐겨찾기")
                .setItems(names, (d, which) -> { list.remove(which); saveBookmarks(list); })
                .setNegativeButton("닫기", null)
                .show();
    }

    // ---------- 메뉴 ----------

    private void toggleTlsSplit() {
        if (proxyChanging) return;
        if (tlsSplitProxy != null) { applyTlsSplit(false, web::reload); return; }
        new AlertDialog.Builder(this)
                .setTitle("VPN 없이 TLS 분할 시험")
                .setMessage("HTTPS 연결의 첫 요청을 나눠 보내 일부 연결 차단 환경에서 접속을 시험해요. "
                        + "사이트 이름·DNS·IP를 숨기는 기능은 아니에요. HTTP 연결에는 적용되지 않아요. "
                        + "시스템 프록시 설정을 대신하므로 기존 프록시가 필요하면 켜지 마세요. "
                        + "재생이나 접속이 불안정하면 메뉴에서 다시 꺼 주세요.")
                .setPositiveButton("켜고 새로고침", (d, w) -> applyTlsSplit(true, web::reload))
                .setNegativeButton("취소", null).show();
    }

    private void applyTlsSplit(boolean enabled, Runnable after) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            prefs.edit().putBoolean(KEY_TLS_SPLIT, false).apply();
            Toast.makeText(this, "이 WebView는 TLS 분할 시험을 지원하지 않아요. WebView 업데이트를 확인해 주세요.", Toast.LENGTH_LONG).show();
            after.run();
            return;
        }
        proxyChanging = true;
        web.stopLoading();
        try {
            if (enabled) {
                tlsSplitProxy = new TlsSplitProxy();
                ProxyConfig config = new ProxyConfig.Builder()
                        .addProxyRule("http://127.0.0.1:" + tlsSplitProxy.port(), ProxyConfig.MATCH_HTTPS)
                        .addDirect(ProxyConfig.MATCH_HTTP).build();
                ProxyController.getInstance().setProxyOverride(config, this::runOnUiThread, () -> {
                    if (isFinishing() || isDestroyed()) return;
                    proxyChanging = false;
                    prefs.edit().putBoolean(KEY_TLS_SPLIT, true).apply();
                    after.run();
                });
            } else {
                ProxyController.getInstance().clearProxyOverride(this::runOnUiThread, () -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (tlsSplitProxy != null) tlsSplitProxy.close();
                    tlsSplitProxy = null;
                    proxyChanging = false;
                    prefs.edit().putBoolean(KEY_TLS_SPLIT, false).apply();
                    after.run();
                });
            }
        } catch (java.io.IOException | RuntimeException failure) {
            proxyChanging = false;
            Toast.makeText(this, "TLS 분할 설정을 적용하지 못했어요. 기존 연결 설정으로 복구해요.", Toast.LENGTH_LONG).show();
            if (!enabled) {
                // Keep the working relay alive if clearing the override failed.
                after.run();
                return;
            }
            if (tlsSplitProxy != null) tlsSplitProxy.close();
            tlsSplitProxy = null;
            prefs.edit().putBoolean(KEY_TLS_SPLIT, false).apply();
            try {
                proxyChanging = true;
                ProxyController.getInstance().clearProxyOverride(this::runOnUiThread, () -> {
                    proxyChanging = false;
                    if (!isFinishing() && !isDestroyed()) after.run();
                });
            } catch (RuntimeException recoveryFailed) {
                proxyChanging = false;
                Toast.makeText(this, "연결 설정을 복구하지 못했어요. 앱을 완전히 종료한 뒤 다시 열어 주세요.", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showMenu() {
        cancelRemoteInput();
        boolean desktop = prefs.getBoolean(KEY_DESKTOP, false);
        String[] items = {
                "주소창으로 이동",
                "리모컨 방식: " + (nav == NAV_FOCUS ? "자동 이동" : nav == NAV_CURSOR ? "커서" : "끔") + " → 바꾸기",
                "영상 자동 전체화면: " + (prefs.getBoolean(KEY_AUTOFS, true) ? "켬" : "끔") + " → 바꾸기",
                "광고 차단: " + (adBlocking() ? "켬 (목록 " + adblock.size() + "개, 이번 실행 " + blockedCount + "건 막음)" : "끔") + " → 바꾸기",
                desktop ? "모바일 버전으로 보기" : "PC 버전으로 보기",
                "집TV 홈 주소 변경",
                "업데이트 확인 (현재 " + BuildConfig.VERSION_NAME + ")",
                "앱 종료",
                "TLS 분할 시험: " + (proxyChanging ? "적용 중" : tlsSplitProxy != null ? "켬" : "끔") + " → 바꾸기"
        };
        new AlertDialog.Builder(this)
                .setTitle("집TV 브라우저")
                .setItems(items, (d, which) -> {
                    if (which == 0) focusAddress();
                    else if (which == 1) {
                        setNav(nav == NAV_FOCUS ? NAV_CURSOR : nav == NAV_CURSOR ? NAV_OFF : NAV_FOCUS);
                        Toast.makeText(this, nav == NAV_FOCUS ? "자동 이동: 방향키로 링크·버튼 사이를 이동해요."
                                : nav == NAV_CURSOR ? "커서: 방향키로 커서를 움직이고 확인으로 클릭해요."
                                : "리모컨 방식을 껐어요.", Toast.LENGTH_LONG).show();
                    }
                    else if (which == 2) {
                        boolean next = !prefs.getBoolean(KEY_AUTOFS, true);
                        prefs.edit().putBoolean(KEY_AUTOFS, next).apply();
                        if (!next && pseudoFs) exitPseudoFs();
                        Toast.makeText(this, next ? "외부 사이트 영상이 재생되면 자동으로 전체화면이 돼요." : "영상 자동 전체화면을 껐어요.", Toast.LENGTH_SHORT).show();
                    }
                    else if (which == 3) {
                        prefs.edit().putBoolean(KEY_ADBLOCK, !adBlocking()).apply();
                        Toast.makeText(this, adBlocking() ? "광고 차단을 켰어요." : "광고 차단을 껐어요. 화면을 새로 불러와요.", Toast.LENGTH_SHORT).show();
                        web.reload();
                    }
                    else if (which == 4) {
                        prefs.edit().putBoolean(KEY_DESKTOP, !desktop).apply();
                        applyUserAgent();
                        web.reload();
                    } else if (which == 5) showHomeDialog(false);
                    else if (which == 6) updater.check(true);
                    else if (which == 8) toggleTlsSplit();
                    else finish();
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    private void focusAddress() {
        address.requestFocus();
        // 메뉴 창이 닫히며 선택이 풀리지 않도록 한 박자 뒤에 전체 선택한다(입력하면 기존 주소가 바뀜).
        address.post(address::selectAll);
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(address, InputMethodManager.SHOW_IMPLICIT);
    }

    // ---------- 리모컨 커서 ----------

    private void setCursor(boolean on) {
        cursorOn = on;
        cursor.setVisibility(on ? View.VISIBLE : View.GONE);
        placeCursor();
    }

    private void setNav(int mode) {
        clearCursorTap();
        stopCursorMotion();
        nav = mode;
        cursorFromFocus = false;
        setCursor(mode == NAV_CURSOR);
        if (mode == NAV_FOCUS) injectNav();
        else web.evaluateJavascript("window.__tvnav&&window.__tvnav.off()", null);
    }

    private void injectNav() {
        if (nav == NAV_FOCUS && !navScript.isEmpty()) web.evaluateJavascript(navScript, null);
    }

    /** 자동 이동 모드: 방향키·확인을 페이지 스크립트로 보내고 결과에 따라 처리한다. */
    private void navKey(String name) {
        web.evaluateJavascript("window.__tvnav?window.__tvnav.key('" + name + "'):'none'", result -> {
            String r = result == null ? "" : result.replace("\"", "");
            if (r.equals("none")) {
                injectNav(); // 아직 스크립트가 없으면 넣고 다시 시도
                web.postDelayed(() -> web.evaluateJavascript("window.__tvnav&&window.__tvnav.key('" + name + "')", null), 120);
            } else if (r.equals("edge") && name.equals("up")) {
                focusToolbar();
            } else if (r.startsWith("iframe:")) {
                String[] p = r.substring(7).split(",");
                try {
                    cursorAt(Float.parseFloat(p[0]), Float.parseFloat(p[1]));
                } catch (NumberFormatException ignored) {
                }
            }
        });
    }

    /** 다른 사이트 플레이어(iframe) 위에 커서를 올려 커서 모드로 바꾼다. 뒤로 버튼으로 돌아온다. */
    private void cursorAt(float fx, float fy) {
        cx = Math.max(0, Math.min(web.getWidth() - 1, fx * web.getWidth()));
        cy = Math.max(0, Math.min(web.getHeight() - 1, fy * web.getHeight()));
        setNav(NAV_CURSOR);
        cursorFromFocus = true;
        Toast.makeText(this, "플레이어 조작은 커서로 해요. 끝나면 뒤로 버튼을 누르세요.", Toast.LENGTH_LONG).show();
    }

    private final class NavBridge {
        @android.webkit.JavascriptInterface
        public void editing(boolean on) {
            runOnUiThread(() -> pageEditing = on);
        }

        /** 광고 가리기 스크립트(adblock.js)가 켜져 있는지 묻는다. */
        @android.webkit.JavascriptInterface
        public boolean adblockOn() {
            return adBlocking(); // 집TV 화면에는 가릴 광고 자리가 없어 그대로 둬도 된다
        }

        @android.webkit.JavascriptInterface
        public boolean isHomeHost(String host) {
            String homeHost = Uri.parse(home()).getHost();
            return host != null && homeHost != null && homeHost.equalsIgnoreCase(host);
        }

        /** 이 프레임 주소(호스트)에 넣을 광고 칸 숨김 CSS(국내 필터 목록의 사이트별·전체 규칙). */
        @android.webkit.JavascriptInterface
        public String adCss(String host) {
            if (!adBlocking() || host == null || host.length() > 253) return "";
            return adblock.cssFor(host);
        }

        /** 프레임 도우미(hidebars.js): 그 프레임에서 소리 나는 영상이 재생 중인지. 다른 앱 소리와 구분하려고 쓴다. */
        @android.webkit.JavascriptInterface
        public void media(String frame, boolean on) {
            if (frame == null || frame.length() > 64) return;
            runOnUiThread(() -> {
                if (on) mediaFrames.add(frame);
                else mediaFrames.remove(frame);
            });
        }

        /** Volume-key routing also counts muted video; auto-fullscreen still uses audible media. */
        @android.webkit.JavascriptInterface
        public void playback(String frame, boolean on) {
            if (frame == null || frame.length() > 64) return;
            runOnUiThread(() -> {
                if (on) playbackFrames.add(frame);
                else playbackFrames.remove(frame);
            });
        }
    }

    private void placeCursor() {
        int r = dp(11);
        cursor.setX(cx - r);
        cursor.setY(cy - r);
    }

    private static int cursorDirection(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return CursorMotion.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return CursorMotion.RIGHT;
            case KeyEvent.KEYCODE_DPAD_UP: return CursorMotion.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return CursorMotion.DOWN;
            default: return 0;
        }
    }

    private boolean cursorCanMove() {
        return cursorOn && hasWindowFocus() && (externalCustom
                ? customView != null && customView.isShown() : customView == null && web.hasFocus());
    }

    private void scheduleCursorFrame() {
        if (!cursorFramePosted && cursorMotion.isMoving()) {
            cursorFramePosted = true;
            Choreographer.getInstance().postFrameCallback(cursorFrame);
        }
    }

    private void cancelCursorFrame() {
        if (cursorFramePosted) Choreographer.getInstance().removeFrameCallback(cursorFrame);
        cursorFramePosted = false;
    }

    private void stopCursorMotion() {
        cursorMotion.stop();
        cancelCursorFrame();
        cursorScrollAt = 0;
    }

    private long cursorInputTimeout() {
        return Math.max(1000, ViewConfiguration.getKeyRepeatTimeout() + ViewConfiguration.getKeyRepeatDelay() * 4L);
    }

    private void advanceCursor(long frameTimeNs) {
        cursorFramePosted = false;
        long now = SystemClock.uptimeMillis();
        // Use elapsed real time with a bounded step so a late frame never causes a jump.
        if (!cursorCanMove() || !cursorMotion.advance(System.nanoTime(), now, cursorInputTimeout())) {
            stopCursorMotion();
            return;
        }
        lastKeyAt = now;
        float density = getResources().getDisplayMetrics().density;
        if (cursorMotion.deltaX() != 0 || cursorMotion.deltaY() != 0)
            moveCursorBy(cursorMotion.deltaX() * density, cursorMotion.deltaY() * density, now);
        scheduleCursorFrame();
    }

    private void moveCursorBy(float dx, float dy, long now) {
        View surface = externalCustom ? customView : web;
        float w = surface.getWidth(), h = surface.getHeight();
        float nx = cx + dx, ny = cy + dy;
        boolean edgeX = nx < 0 || nx > w - 1, edgeY = ny < 0 || ny > h - 1;
        cx = Math.max(0, Math.min(w - 1, nx));
        cy = Math.max(0, Math.min(h - 1, ny));
        placeCursor();
        if (pseudoFs || externalCustom) return;
        if (edgeY && dy < 0 && !web.canScrollVertically(-1)) {
            focusToolbar();
            return;
        }
        // Preserve the old ~20Hz edge-scroll pace independently of display refresh rate.
        if ((edgeX || edgeY) && now >= cursorScrollAt) {
            cursorScrollAt = now + 50;
            wheel(edgeY ? -Math.signum(dy) : 0, edgeX ? -Math.signum(dx) : 0);
        }
    }

    private void cursorDirectionKey(KeyEvent event, int direction) {
        long now = SystemClock.uptimeMillis();
        cursorMotion.expire(now, cursorInputTimeout());
        if (event.getAction() == KeyEvent.ACTION_UP) {
            cursorMotion.keyUp(direction, now);
        } else if (event.getAction() == KeyEvent.ACTION_DOWN && cursorCanMove()) {
            if (event.getRepeatCount() > 0 && !cursorMotion.isHeld(direction)) return;
            flushCursorTap();
            if (confirmKey != -1 || touchActive) cancelRemoteInput();
            boolean fresh = cursorMotion.keyDown(direction, event.getRepeatCount() > 0, now);
            // A small immediate nudge keeps short taps precise and responsive.
            if (fresh && cursorMotion.isMoving()) {
                int dx = cursorMotion.horizontal(), dy = cursorMotion.vertical();
                float step = 4f * getResources().getDisplayMetrics().density;
                if (dx != 0 && dy != 0) step *= .70710678f;
                moveCursorBy(dx * step, dy * step, now);
            }
        }
        if (cursorMotion.isMoving()) scheduleCursorFrame(); else cancelCursorFrame();
    }

    private void focusToolbar() {
        stopCursorMotion();
        if (chromeAutoHidden) showChrome();
        View first = toolbar.getChildAt(0);
        if (first != null) first.requestFocus();
    }

    /** 커서가 화면 끝에 닿으면 마우스 휠처럼 커서 아래 영역을 스크롤한다. */
    private void wheel(float vertical, float horizontal) {
        long t = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties[] pp = {new MotionEvent.PointerProperties()};
        pp[0].id = 0;
        pp[0].toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords[] pc = {new MotionEvent.PointerCoords()};
        pc[0].x = cx;
        pc[0].y = cy;
        pc[0].setAxisValue(MotionEvent.AXIS_VSCROLL, vertical * 2);
        pc[0].setAxisValue(MotionEvent.AXIS_HSCROLL, horizontal * 2);
        MotionEvent ev = MotionEvent.obtain(t, t, MotionEvent.ACTION_SCROLL, 1, pp, pc, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0);
        web.dispatchGenericMotionEvent(ev);
        ev.recycle();
    }

    private boolean externalFullscreen() {
        return tv && !isHome(String.valueOf(web.getUrl())) && (pseudoFs || externalCustom);
    }

    private void cancelRemoteInput() {
        volumeScrollGeneration = -1;
        clearCursorTap();
        stopCursorMotion();
        ui.removeCallbacks(confirmLongPress);
        if (confirmKey != -1) swallowUp = confirmKey;
        confirmKey = -1;
        confirmHeld = false;
        if (touchActive) touch(MotionEvent.ACTION_CANCEL);
    }

    private boolean validCursorTap(CursorTap tap) {
        return tap.generation == pageGeneration && tap.url.equals(String.valueOf(web.getUrl()))
                && nav == NAV_CURSOR && web.hasFocus() && hasWindowFocus() && customView == null && !pseudoFs
                && tap.width == web.getWidth() && tap.height == web.getHeight();
    }

    private void clearCursorTap() {
        if (pendingCursorTap != null) ui.removeCallbacks(pendingCursorTap.click);
        pendingCursorTap = null;
        confirmDoubleTap = null;
    }

    private void clickCursorTap(CursorTap tap) {
        if (!validCursorTap(tap)) return;
        float previousX = cx, previousY = cy;
        cx = tap.x; cy = tap.y;
        touch(MotionEvent.ACTION_DOWN); touch(MotionEvent.ACTION_UP);
        cx = previousX; cy = previousY;
    }

    private void finishCursorTap(CursorTap tap) {
        if (pendingCursorTap != tap) return;
        clearCursorTap();
        clickCursorTap(tap);
    }

    private void flushCursorTap() {
        CursorTap tap = pendingCursorTap;
        if (tap == null) return;
        clearCursorTap();
        if (!tap.expanding) {
            clickCursorTap(tap);
            if (tap.second != null) clickCursorTap(tap.second);
        }
    }

    private void prepareCursorDoubleTap() {
        CursorTap first = pendingCursorTap;
        confirmDoubleTap = null;
        if (first == null) return;
        float slop = ViewConfiguration.get(this).getScaledDoubleTapSlop();
        float dx = cx - first.x, dy = cy - first.y;
        if (validCursorTap(first) && !first.expanding
                && SystemClock.uptimeMillis() - first.releasedAt <= ViewConfiguration.getDoubleTapTimeout()
                && dx * dx + dy * dy <= slop * slop) {
            first.secondDown = true;
            confirmDoubleTap = first;
            ui.removeCallbacks(first.click);
        } else flushCursorTap();
    }

    private void expandCursorDoubleTap(CursorTap first) {
        if (pendingCursorTap != first) return;
        if (!validCursorTap(first)) { clearCursorTap(); return; }
        first.expanding = true;
        ui.removeCallbacks(first.click);
        CursorTap second = first.second;
        String call = "window.__homeTvFs.onAt(" + (second.x / Math.max(1, second.width)) + ","
                + (second.y / Math.max(1, second.height)) + ",false,true," + JSONObject.quote(first.target) + ")";
        enterPseudoFs(first.url, call, first);
    }

    private void handleCursorTap() {
        CursorTap second = new CursorTap(confirmX, confirmY);
        CursorTap first = confirmDoubleTap;
        confirmDoubleTap = null;
        if (first != null && pendingCursorTap == first && first.secondDown && validCursorTap(first)) {
            first.second = second;
            if (first.probed) expandCursorDoubleTap(first);
            return;
        }
        flushCursorTap();
        if (!validCursorTap(second)) return;
        if (fsScript.isEmpty()) { clickCursorTap(second); return; }
        pendingCursorTap = second;
        String call = fsScript + ";window.__homeTvFs.probeAt(" + (second.x / Math.max(1, second.width))
                + "," + (second.y / Math.max(1, second.height)) + ",false)";
        web.evaluateJavascript(call, result -> {
            if (pendingCursorTap != second) return;
            if (!validCursorTap(second)) { clearCursorTap(); return; }
            String id = result == null ? "none" : result.replace("\"", "");
            second.probed = true;
            if (id.equals("none") || id.equals("null")) { flushCursorTap(); return; }
            second.target = id;
            if (second.second != null) expandCursorDoubleTap(second);
            else if (!second.secondDown) ui.postDelayed(second.click,
                    Math.max(0, second.releasedAt + ViewConfiguration.getDoubleTapTimeout() - SystemClock.uptimeMillis()));
        });
    }

    private void touch(int action) {
        long t = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) {
            touchDownTime = t;
            touchTarget = externalCustom ? customView : web;
            touchActive = true;
        } else if (!touchActive) return;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) touchActive = false;
        MotionEvent ev = MotionEvent.obtain(touchDownTime, t, action, cx, cy, 0);
        ev.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        touchTarget.dispatchTouchEvent(ev);
        ev.recycle();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (handleVolumeScroll(e)) return true;
        int direction = cursorDirection(k);
        // Release is authoritative even if the WebView lost focus after key-down.
        if (direction != 0 && e.getAction() == KeyEvent.ACTION_UP) {
            long now = SystemClock.uptimeMillis();
            cursorMotion.expire(now, cursorInputTimeout());
            cursorMotion.keyUp(direction, now);
            if (!cursorMotion.isMoving()) cancelCursorFrame();
        }
        // 영상 재생 중 숨겨 둔 상태에서 키를 누르면 커서만 다시 보인다(위쪽 툴바는 맨 위로 올라갈 때 나타남).
        boolean keyDown = e.getAction() == KeyEvent.ACTION_DOWN;
        // 막대·커서가 숨어 있을 때 첫 방향키·확인은 "보이기"만 한다(바로 일시정지·클릭되지 않게). 뗄 때 신호도 같이 삼킨다.
        if (keyDown && e.getRepeatCount() == 0 && isRevealKey(k)
                && (barsHidden || ((chromeAutoHidden || externalFullscreen()) && cursorOn && cursor.getAlpha() == 0f))) {
            clearCursorTap();
            lastKeyAt = SystemClock.uptimeMillis();
            if (barsHidden) setBars(false);
            cursor.setAlpha(1f);
            swallowUp = k;
            return true;
        }
        if (swallowUp == k) {
            if (!keyDown) swallowUp = -1;
            return true;
        }
        lastKeyAt = SystemClock.uptimeMillis();
        if (chromeAutoHidden || externalFullscreen()) cursor.setAlpha(1f);
        if (barsHidden && keyDown) setBars(false);
        // 뒤로 길게 누르기 = 메뉴(주소창·리모컨 방식·업데이트). 메뉴 버튼 없는 리모컨용.
        if (k == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 1 && customView == null && !pseudoFs) {
                backLongPressed = true;
                showMenu();
                return true;
            }
            if (backLongPressed) {
                if (e.getAction() == KeyEvent.ACTION_UP) backLongPressed = false;
                return true;
            }
            if (e.getAction() == KeyEvent.ACTION_DOWN) return true; // 짧게 누름은 손을 뗄 때 처리
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) { onBackPressed(); return true; }
        }
        // 키보드(PC 에뮬레이터·키보드 리모컨): 백스페이스·Esc = 뒤로. 글자 입력 중의 백스페이스는 그대로 지우기.
        boolean typing = pageEditing || address.hasFocus();
        if (k == KeyEvent.KEYCODE_ESCAPE || (k == KeyEvent.KEYCODE_DEL && !typing)) {
            if (e.getAction() == KeyEvent.ACTION_UP) onBackPressed();
            return true;
        }
        // 외부 사이트 확인: 영상 위 한 번 클릭은 더블탭 판정 후 전달, 두 번/길게 누르기는 확대.
        boolean centerKey = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (confirmKey == k) {
            if (e.getAction() == KeyEvent.ACTION_UP) {
                ui.removeCallbacks(confirmLongPress);
                boolean click = !confirmHeld && !e.isCanceled() && web.hasFocus()
                        && confirmNav == nav && String.valueOf(web.getUrl()).equals(confirmUrl);
                confirmKey = -1;
                if (click) {
                    if (confirmNav == NAV_FOCUS) navKey("enter");
                    else handleCursorTap();
                } else clearCursorTap();
            }
            return true;
        }
        if (centerKey && keyDown && e.getRepeatCount() == 0) {
            stopCursorMotion();
            if (pendingCursorTap != null && pendingCursorTap.expanding) { swallowUp = k; return true; }
        }
        if (centerKey && keyDown && e.getRepeatCount() == 0 && tv && !typing
                && customView == null && !pseudoFs && web.hasFocus()
                && (nav == NAV_CURSOR || nav == NAV_FOCUS) && !isHome(String.valueOf(web.getUrl()))) {
            if (nav == NAV_CURSOR) prepareCursorDoubleTap();
            confirmX = cx; confirmY = cy;
            confirmKey = k;
            confirmNav = nav;
            confirmUrl = String.valueOf(web.getUrl());
            confirmHeld = false;
            ui.postDelayed(confirmLongPress, 650);
            return true;
        }
        if (nav == NAV_FOCUS && customView == null && web.hasFocus()) {
            int code = e.getKeyCode();
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            boolean center = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
            boolean horizontal = code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT;
            // 페이지의 입력칸에 글을 쓰는 중이면 좌우·확인은 입력칸이 쓴다(커서 이동·전송).
            if (pageEditing && (center || horizontal)) return super.dispatchKeyEvent(e);
            String name = code == KeyEvent.KEYCODE_DPAD_UP ? "up" : code == KeyEvent.KEYCODE_DPAD_DOWN ? "down"
                    : code == KeyEvent.KEYCODE_DPAD_LEFT ? "left" : code == KeyEvent.KEYCODE_DPAD_RIGHT ? "right"
                    : center ? "enter" : null;
            if (name != null) {
                if (down && (!center || e.getRepeatCount() == 0)) navKey(name);
                return true;
            }
        }
        if (cursorOn && (externalCustom || customView == null && web.hasFocus())) {
            int code = e.getKeyCode();
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    cursorDirectionKey(e, direction);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (down && e.getRepeatCount() == 0) touch(MotionEvent.ACTION_DOWN);
                    else if (!down) touch(e.isCanceled() ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP);
                    return true;
                default:
                    break;
            }
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN
                && (e.getKeyCode() == KeyEvent.KEYCODE_MENU || e.getKeyCode() == KeyEvent.KEYCODE_SETTINGS)) {
            showMenu();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private int volumeScrollKeys;
    private int volumeScrollGeneration = -1;
    private final java.util.Set<String> playbackFrames = new java.util.HashSet<>();

    private boolean volumeScrollScope() {
        return tv && cursorOn && hasWindowFocus() && !pageEditing && !address.hasFocus()
                && !isHome(String.valueOf(web.getUrl()))
                && (externalCustom || customView == null && web.hasFocus());
    }

    private boolean videoPlayingForVolume() {
        if (!playbackFrames.isEmpty()) return true;
        if (!barsInAllFrames) {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            return am != null && am.isMusicActive();
        }
        return false;
    }

    private boolean handleVolumeScroll(KeyEvent e) {
        int code = e.getKeyCode();
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        int bit = code == KeyEvent.KEYCODE_VOLUME_UP ? 1 : 2;
        if (e.getAction() == KeyEvent.ACTION_UP) {
            boolean handled = (volumeScrollKeys & bit) != 0;
            volumeScrollKeys &= ~bit;
            return handled;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (e.getRepeatCount() == 0) {
            volumeScrollKeys &= ~bit;
            if (volumeScrollScope() && !videoPlayingForVolume()) {
                volumeScrollKeys |= bit;
                volumeScrollGeneration = pageGeneration;
            }
        }
        if ((volumeScrollKeys & bit) == 0) return false;
        // Keep down/repeat/up paired. Starting playback during a held scroll stops movement
        // without suddenly changing volume; the next press uses the new playback state.
        if (!e.isCanceled() && volumeScrollGeneration == pageGeneration && volumeScrollScope() && !videoPlayingForVolume()) {
            lastKeyAt = SystemClock.uptimeMillis();
            int generation = pageGeneration;
            float fx = Math.max(0, Math.min(1, cx / Math.max(1, web.getWidth())));
            float fy = Math.max(0, Math.min(1, cy / Math.max(1, web.getHeight())));
            int direction = code == KeyEvent.KEYCODE_VOLUME_UP ? -1 : 1;
            web.evaluateJavascript("window.__homeTvScrollAt?window.__homeTvScrollAt(" + fx + "," + fy + "," + direction + "," + barsInAllFrames + "):false", result -> {
                if ("false".equals(result) && generation == pageGeneration && volumeScrollScope() && !videoPlayingForVolume())
                    wheel(-direction, 0);
            });
        }
        return true;
    }

    @Override
    public void onBackPressed() {
        cancelRemoteInput();
        if (customView != null) {
            exitFullscreen();
        } else if (pseudoFs) {
            exitPseudoFs();
        } else if (address.hasFocus() || (toolbar.hasFocus() && !web.hasFocus())) {
            hideKeyboard();
            web.requestFocus();
        } else if (nav == NAV_CURSOR && cursorFromFocus && tv && !isHome(String.valueOf(web.getUrl()))) {
            // 자동 이동 중 플레이어 조작용으로 바뀐 커서 모드에서 뒤로 = 자동 이동으로 복귀
            setNav(NAV_FOCUS);
        } else if (pageEditing) {
            pageEditing = false;
            hideKeyboard();
            web.evaluateJavascript("window.__tvnav&&window.__tvnav.back()", null);
        } else {
            goBackOrMenu();
        }
    }

    private void goBackOrMenu() {
        if (web.canGoBack()) web.goBack();
        else showMenu();
    }

    // ---------- 시스템 ----------

    private boolean isTv() {
        UiModeManager ui = (UiModeManager) getSystemService(Context.UI_MODE_SERVICE);
        return ui != null && ui.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
        else if (web != null) cancelRemoteInput();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    // ---------- 외부 사이트 영상 재생 중 툴바·진행 막대·커서 자동 숨김 ----------
    // 앱에서 소리가 나는 동안(다른 사이트 플레이어가 iframe 안에 있어도 알 수 있다) 3초간 리모컨 입력이 없으면
    // 위쪽 주소창·툴바·진행 막대와 커서 점을 숨긴다. 재생이 멈추거나 다른 페이지로 가면 다시 보인다.
    private static final long CHROME_IDLE_MS = 3000;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private long lastKeyAt;
    private boolean chromeAutoHidden;
    private final Runnable mediaWatch = new Runnable() {
        @Override
        public void run() {
            checkMedia();
            ui.postDelayed(this, 1000);
        }
    };

    private void checkMedia() {
        String url = String.valueOf(web.getUrl());
        // 리모컨으로 쓰는 TV에서만(폰은 터치라 입력 없음으로 잘못 판단할 수 있다). 집TV 화면은 웹이 직접 처리한다.
        if (!tv || isHome(url)) {
            if (chromeAutoHidden) showChrome();
            if (barsHidden) setBars(false);
            return;
        }
        // 모든 프레임에 도우미가 들어간 WebView 는 페이지 안 영상 재생만 본다. 아니면 기기 소리 재생 여부로 대신한다.
        boolean playing;
        if (barsInAllFrames) playing = !mediaFrames.isEmpty();
        else {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            playing = am != null && am.isMusicActive();
        }
        // 전체화면(사이트 전체화면 또는 자동 전체화면)에서 3초간 입력이 없으면 사이트 플레이어의 조작 막대를 숨긴다.
        boolean fullscreen = customView != null || pseudoFs;
        boolean quiet = SystemClock.uptimeMillis() - lastKeyAt > CHROME_IDLE_MS;
        if (playing && quiet && fullscreen && !barsHidden) setBars(true);
        else if ((!playing || !fullscreen) && barsHidden) setBars(false);
        if (externalFullscreen() && quiet) cursor.setAlpha(0f);
        if (customView != null) return;
        playingTicks = playing ? playingTicks + 1 : 0;
        // 1~2초 이상 계속 재생되면 자동 전체화면(같은 페이지에서 뒤로로 빠져나온 뒤에는 다시 하지 않는다).
        if (playingTicks >= 2 && confirmKey == -1 && pendingCursorTap == null && !pseudoFs && tv && prefs.getBoolean(KEY_AUTOFS, true) && !fsScript.isEmpty()
                && !url.equals(fsDoneUrl) && SystemClock.uptimeMillis() > fsRetryAt && !address.hasFocus()) {
            enterPseudoFs(url);
        }
        boolean idle = SystemClock.uptimeMillis() - lastKeyAt > CHROME_IDLE_MS;
        if (playing && idle && !chromeAutoHidden && !toolbar.hasFocus() && !address.hasFocus()) hideChrome();
        else if (!playing && chromeAutoHidden && !pseudoFs) showChrome();
        else if (playing && idle && chromeAutoHidden && cursor.getAlpha() > 0f) cursor.setAlpha(0f);
    }

    // ---------- 전체화면 중 사이트 플레이어 조작 막대 숨김 ----------
    private String barsScript = "";
    private String liteScript = "";
    private boolean liteInAllFrames;
    private boolean barsInAllFrames;
    private boolean barsHidden;
    private final java.util.Set<String> mediaFrames = new java.util.HashSet<>();
    private int swallowUp = -1;

    private static boolean isRevealKey(int k) {
        return k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN || k == KeyEvent.KEYCODE_DPAD_LEFT
                || k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER
                || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    private void setBars(boolean hide) {
        barsHidden = hide;
        String call = "window.__homeTvBars&&window.__homeTvBars(" + hide + ")";
        // 모든 프레임 주입이 안 되는 WebView 에서는 맨 위 프레임에라도 넣는다.
        web.evaluateJavascript(barsInAllFrames ? call : barsScript + ";" + call, null);
    }

    // ---------- 광고 차단 ----------
    private AdBlock adblock;
    private String adScript = "";
    private boolean adsInAllFrames;
    private volatile boolean pageIsHome = true;
    private volatile int blockedCount;
    private long adToastAt;

    private boolean adBlocking() {
        return prefs.getBoolean(KEY_ADBLOCK, true);
    }

    private volatile String pageHost = "";
    private String lastPopup = "";
    private long lastPopupAt;

    /**
     * 누른 뒤 뜨는 새 창을 열지: 광고 목록에 있으면 막고, 지금 사이트와 다른 사이트로 가는 창은 한 번 막는다
     * (불법·광고 사이트는 아무 데나 누르면 광고 창을 띄운다). 같은 창을 10초 안에 다시 누르면 연다.
     */
    private boolean popupAllowed(Uri target) {
        if (!adBlocking() || pageIsHome) return true;
        String host = target.getHost();
        if (adblock.blockedRequest(target.toString(), host, pageHost)) return false;
        if (FilterList.site(host).equals(FilterList.site(pageHost))) return true;
        long now = SystemClock.uptimeMillis();
        String key = FilterList.site(host);
        if (key.equals(lastPopup) && now - lastPopupAt < 10000) return true;
        lastPopup = key;
        lastPopupAt = now;
        Toast.makeText(this, "다른 사이트 새 창(광고일 수 있어요)을 막았어요. 열려면 10초 안에 한 번 더 누르세요.", Toast.LENGTH_LONG).show();
        adToastAt = now; // 아래 일반 안내와 겹치지 않게
        return false;
    }

    private void adBlockedToast() {
        long now = SystemClock.uptimeMillis();
        if (now - adToastAt < 5000) return;
        adToastAt = now;
        Toast.makeText(this, "광고 페이지를 막았어요.", Toast.LENGTH_SHORT).show();
    }

    // ---------- 자동 전체화면(외부 사이트) ----------
    private String fsScript = "";
    private boolean pseudoFs;
    private int playingTicks;
    private String fsDoneUrl = "";
    private long fsRetryAt;
    private int navBeforeFs = NAV_FOCUS;

    private String readAsset(String name) {
        try (java.io.InputStream in = getAssets().open(name)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /** 페이지에서 가장 큰 영상(또는 플레이어 iframe)을 화면 전체로 키우고, 커서 모드로 바꾼다(커서는 키를 누르면 보임). */
    private void enterPseudoFs(String url) {
        enterPseudoFs(url, "window.__homeTvFs.on()");
    }

    private void enterPseudoFs(String url, String call) {
        enterPseudoFs(url, call, null);
    }

    private void enterPseudoFs(String url, String call, CursorTap tap) {
        if (!tv || isHome(url) || customView != null || pseudoFs) return;
        int generation = pageGeneration;
        fsRetryAt = SystemClock.uptimeMillis() + 5000;
        web.evaluateJavascript("window.__homeTvStrict=" + barsInAllFrames + ";" + fsScript + ";" + call, result -> {
            String r = result == null ? "" : result.replace("\"", "");
            if (tap != null && (pendingCursorTap != tap || !validCursorTap(tap))) {
                if (pendingCursorTap == tap) clearCursorTap();
                if (r.equals("on") && !pseudoFs) web.evaluateJavascript("window.__homeTvFs&&window.__homeTvFs.offIf(" + JSONObject.quote(tap.target) + ")", null);
                return;
            }
            if (!r.equals("on") || generation != pageGeneration || !url.equals(String.valueOf(web.getUrl()))) {
                if (tap != null && pendingCursorTap == tap) clearCursorTap();
                return;
            }
            pseudoFs = true;
            fsDoneUrl = url;
            navBeforeFs = nav;
            cancelRemoteInput();
            hideChrome();
            web.requestFocus();
            web.post(() -> {
                if (!pseudoFs || generation != pageGeneration || customView != null) return;
                cx = holder.getWidth() / 2f;
                cy = holder.getHeight() / 2f;
                setNav(NAV_CURSOR);
                cursor.setAlpha(1f);
                lastKeyAt = SystemClock.uptimeMillis();
            });
            Toast.makeText(this, "전체화면으로 봐요. 뒤로 버튼을 누르면 원래 화면으로 돌아가요.", Toast.LENGTH_SHORT).show();
        });
    }

    private void exitPseudoFs() {
        cancelRemoteInput();
        pseudoFs = false;
        web.evaluateJavascript("window.__homeTvFs&&window.__homeTvFs.off()", null);
        setNav(navBeforeFs);
        showChrome();
    }

    private void hideChrome() {
        chromeAutoHidden = true;
        toolbar.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        cursor.setAlpha(0f);
        hideSystemBars();
    }

    private void showChrome() {
        chromeAutoHidden = false;
        toolbar.setVisibility(View.VISIBLE);
        progress.setVisibility(web.getProgress() >= 100 ? View.INVISIBLE : View.VISIBLE);
        cursor.setAlpha(1f);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(mediaWatch);
        pageGeneration++;
        cancelRemoteInput();
        CookieManager.getInstance().flush();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        ui.removeCallbacks(mediaWatch);
        ui.postDelayed(mediaWatch, 1000);
    }

    @Override
    protected void onDestroy() {
        cancelRemoteInput();
        ui.removeCallbacks(mediaWatch);
        if (tlsSplitProxy != null) tlsSplitProxy.close();
        web.destroy();
        super.onDestroy();
    }
}
