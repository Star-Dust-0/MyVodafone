package io.github.stardust.myvodafone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.stardust.myvodafone.data.local.AccountCache;
import io.github.stardust.myvodafone.domain.model.AccountSnapshot;
import io.github.stardust.myvodafone.data.Credentials;
import io.github.stardust.myvodafone.data.LoginError;
import io.github.stardust.myvodafone.data.SessionCookies;
import io.github.stardust.myvodafone.core.security.MultiSessionStore;
import io.github.stardust.myvodafone.domain.model.LineType;
import io.github.stardust.myvodafone.domain.model.SavedLine;
import io.github.stardust.myvodafone.data.VodafoneClient;
import io.github.stardust.myvodafone.ui.HomeScreen;
import io.github.stardust.myvodafone.ui.MoreScreen;
import io.github.stardust.myvodafone.ui.PlanScreen;
import io.github.stardust.myvodafone.ui.SignInScreen;
import io.github.stardust.myvodafone.ui.ServicesScreen;
import io.github.stardust.myvodafone.ui.UiKit;

/**
 * Native Arabic account client: signs in to the operator's own site and shows the figures it reports.
 *
 * <p>The activity owns the window, the session and the navigation; the screens themselves live in
 * {@code ui/} and are built from {@link UiKit}. Nothing here writes to the account: anything that
 * changes it is opened on the operator's own site in the browser.
 */
public final class MainActivity extends Activity
        implements SignInScreen.Host, HomeScreen.Host, PlanScreen.Host, ServicesScreen.Host, MoreScreen.Host {
    private enum Screen { SIGN_IN, DASHBOARD, SITE }

    private static final String[] TABS = {"الرئيسية", "الباقة", "الخدمات", "المزيد"};
    private static final String[] TAB_ICONS = {"home", "mobile", "bars", "menu"};
    /** The official site, opened in the browser for anything that writes to the account. */
    private static final String SITE_HOME = "https://web.vodafone.com.eg/spa/myHome";
    private static final String SITE_PORTAL = "https://web.vodafone.com.eg/";
    private static final String SITE_ORIGIN = "https://web.vodafone.com.eg";
    private static final String SITE_STORES = "https://web.vodafone.com.eg/en/store-locator";
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private FrameLayout root, stage;
    private UiKit kit;
    private Screen screen = Screen.SIGN_IN;
    private int tab;
    private boolean remember = true;
    private final int[] scrollOffsets = new int[TABS.length];
    private ScrollView pageScroll;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private MultiSessionStore sessions;
    private AccountCache cache;
    private VodafoneClient client;
    private AccountSnapshot account;
    private Credentials credentials;
    private LoginError signInFailure;
    private VodafoneClient.Diagnostics lastDiagnostics;
    private boolean busy;
    private String phoneValue = "", passwordValue = "";
    private android.app.Dialog browserDialog;
    private VodafoneWebFallback browserFallback;

    @Override protected void attachBaseContext(Context base) {
        int appearance = base.getSharedPreferences("display", MODE_PRIVATE).getInt("appearance", 0);
        if (appearance == 0) {
            super.attachBaseContext(base);
            return;
        }
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (appearance == 2 ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        super.attachBaseContext(base.createConfigurationContext(config));
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved != null) {
            screen = Screen.valueOf(saved.getString("screen", Screen.SIGN_IN.name()));
            tab = saved.getInt("tab");
            remember = saved.getBoolean("remember");
            phoneValue = saved.getString("phone", "");
            int[] offsets = saved.getIntArray("offsets");
            if (offsets != null && offsets.length == scrollOffsets.length) {
                System.arraycopy(offsets, 0, scrollOffsets, 0, offsets.length);
            }
        }
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        // Debug builds only: a fixture variant can be chosen when launching, for the screen test.
        DemoData.useVariant(getIntent() == null ? null : getIntent().getStringExtra("demo_variant"));
        sessions = MultiSessionStore.forContext(this);
        // v1.0.4 kept one session in its own preference file; carry it over so nobody signs in again.
        sessions.migrateFromV1IfNeeded(
                () -> MultiSessionStore.legacyPayload(this),
                () -> {
                    MultiSessionStore.forgetLegacy(this);
                    return kotlin.Unit.INSTANCE;
                });
        cache = AccountCache.forContext(this);
        client = new VodafoneClient();
        Credentials restored = saved == null ? savedSession() : null;
        if (restored != null) {
            credentials = restored;
            phoneValue = restored.phone;
            screen = Screen.DASHBOARD;
            // The last reading opens the app with figures straight away; the refresh below replaces it.
            account = cache.load();
        }
        rebuild();
        if (restored != null) refreshAccount(restored);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pageScroll != null && screen == Screen.DASHBOARD) scrollOffsets[tab] = pageScroll.getScrollY();
        out.putIntArray("offsets", scrollOffsets);
        out.putString("screen", screen.name());
        out.putInt("tab", tab);
        out.putBoolean("remember", remember);
        out.putString("phone", phoneValue);
    }

    @Override protected void onDestroy() {
        io.shutdownNow();
        if (browserDialog != null) browserDialog.dismiss();
        if (Build.VERSION.SDK_INT >= 33 && callbackRegistered) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(platformBack);
        }
        super.onDestroy();
    }

    private void goBack() {
        if (screen == Screen.SITE) {
            show(Screen.DASHBOARD);
        } else if (screen == Screen.DASHBOARD && tab != 0) {
            selectTab(0);
        } else if (screen == Screen.DASHBOARD) {
            // Home is the app's own root: Back leaves the app instead of dropping the session.
            finish();
        }
    }

    private void show(Screen target) {
        if (pageScroll != null && screen == Screen.DASHBOARD) scrollOffsets[tab] = pageScroll.getScrollY();
        if (getCurrentFocus() != null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
        }
        screen = target;
        rebuild();
    }

    private void rebuild() {
        pageScroll = null;
        if (siteWeb != null) {
            siteWeb.stopLoading();
            siteWeb.destroy();
            siteWeb = null;
        }
        kit = new UiKit(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(kit.bg);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setFocusableInTouchMode(true);
        stage = new FrameLayout(this);
        stage.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(stage, new FrameLayout.LayoutParams(MATCH, MATCH));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets system = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                stage.setPadding(system.left, system.top, system.right, Math.max(system.bottom, ime.bottom));
            } else {
                stage.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(root);
        applySystemBarAppearance();
        if (screen == Screen.SIGN_IN) signIn();
        else if (screen == Screen.SITE) sitePage();
        else dashboard();
        root.requestFocus();
        root.post(this::applySystemBarAppearance);
        updateBackCallback();
    }

    private void applySystemBarAppearance() {
        boolean dark = kit != null && kit.dark;
        if (Build.VERSION.SDK_INT >= 30) {
            int barFlags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            WindowInsetsController controller = getWindow().getDecorView().getWindowInsetsController();
            if (controller != null) controller.setSystemBarsAppearance(dark ? 0 : barFlags, barFlags);
        } else {
            int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) light |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            View decor = getWindow().getDecorView();
            decor.setSystemUiVisibility((decor.getSystemUiVisibility() & ~light) | (dark ? 0 : light));
        }
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
    }

    private boolean callbackRegistered;
    private OnBackInvokedCallback platformBack;

    private void updateBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean needed = screen != Screen.SIGN_IN;
        if (needed == callbackRegistered) return;
        if (needed) {
            platformBack = Build.VERSION.SDK_INT >= 34 ? predictiveBack() : this::goBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, platformBack);
        } else {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(platformBack);
        }
        callbackRegistered = needed;
    }

    @android.annotation.TargetApi(34)
    private OnBackInvokedCallback predictiveBack() {
        return new android.window.OnBackAnimationCallback() {
            @Override public void onBackProgressed(android.window.BackEvent event) {
                float p = event.getProgress();
                stage.setTranslationX(dp(28) * p * (event.getSwipeEdge() == android.window.BackEvent.EDGE_RIGHT ? -1 : 1));
                stage.setScaleX(1 - 0.035f * p);
                stage.setScaleY(1 - 0.035f * p);
                stage.setAlpha(1 - 0.14f * p);
            }

            @Override public void onBackCancelled() { resetBackMotion(); }

            @Override public void onBackInvoked() { resetBackMotion(); goBack(); }
        };
    }

    private void resetBackMotion() {
        stage.animate().translationX(0).scaleX(1).scaleY(1).alpha(1).setDuration(190).start();
    }

    @android.annotation.SuppressLint("GestureBackNavigation") // Fallback only: API 33+ registers the platform callback above.
    @Override public void onBackPressed() {
        if (screen == Screen.SIGN_IN) super.onBackPressed();
        else goBack();
    }

    /** Builds a page and keeps the scroll view the host saves and restores. */
    private LinearLayout scroller(FrameLayout parent, int margin, int bottom) {
        LinearLayout content = kit.scroller(parent, margin, bottom);
        pageScroll = kit.scroll;
        return content;
    }

    private void signIn() {
        LinearLayout content = scroller(stage, 20, 18);
        new SignInScreen(this, kit, this).build(content);
    }

    /** The page the app opens inside itself: the site's own screen, under the app's own bar. */
    private WebView siteWeb;
    private String sitePath = "/spa/myHome";
    private String siteTitle = "ڤودافون";

    private void openInApp(String path, String title) {
        sitePath = path == null || path.isEmpty() ? "/spa/myHome" : path;
        siteTitle = title == null || title.isEmpty() ? "ڤودافون" : title;
        show(Screen.SITE);
    }

    private void sitePage() {
        LinearLayout column = kit.column();
        column.setBackgroundColor(kit.bg);
        stage.addView(column, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout bar = kit.header(siteTitle, true, null, () -> show(Screen.DASHBOARD));
        kit.pad(bar, 20, 8, 20, 8);
        column.addView(bar, new LinearLayout.LayoutParams(MATCH, WRAP));
        siteWeb = new WebView(this);
        WebSettings settings = siteWeb.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setGeolocationEnabled(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= 26) settings.setSafeBrowsingEnabled(true);
        android.webkit.CookieManager cookies = android.webkit.CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(siteWeb, true);
        // The client's cookies and the WebView's are separate stores; hand over what the app has so
        // the page can start from the same session, and let the site's own sign-in cover the rest.
        SessionCookies.share("vodafone.com.eg");
        siteWeb.setBackgroundColor(kit.bg);
        // Without a client of its own, the first redirect leaves the app for an external browser and
        // the view stays blank. Every hop of the site's own flow stays in this view instead.
        siteWeb.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return false;
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                return false;
            }

            // A WebView with history of its own answers the system back gesture itself, so Back
            // walked inside the page instead of leaving it. One entry, one way out: the app's bar.
            @Override public void onPageFinished(WebView view, String url) {
                view.clearHistory();
            }
        });
        column.addView(siteWeb, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        siteWeb.loadUrl(SITE_ORIGIN + sitePath);
    }

    private FrameLayout pageLayer, navLayer;
    private LinearLayout navRow;
    private View navPill;
    private DockBackdrop dockBackdrop;
    private LinearLayout[] navItems;

    /** The account to draw: the live one, or the debug fixtures in a debug build. */
    private AccountSnapshot shownAccount() {
        if (account != null) return account;
        return DemoData.account();
    }

    /** Shown when there is no account to draw yet: fetching, or the last attempt failed. */
    private void dashboardPending() {
        LinearLayout content = scroller(stage, 20, 40);
        kit.gap(content, 60);
        kit.centeredView(content, kit.iconBubble("lock", kit.accentWash, kit.accentInk, 74, 26));
        kit.gap(content, 24);
        kit.add(content, kit.center(busy ? "بنجيب بيانات حسابك…" : "مش قادرين نعرض بياناتك", 24, kit.ink, true));
        kit.gap(content, 12);
        if (!busy && signInFailure != null) kit.add(content, kit.center(errorMessage(signInFailure), 14, kit.weak, false));
        kit.gap(content, 32);
        kit.add(content, kit.button("جرب تاني", true, this::refreshNow));
        kit.gap(content, 10);
        kit.add(content, kit.button("تسجيل الخروج", false, this::confirmSignOut));
    }

    private void dashboard() {
        if (shownAccount() == null) {
            dashboardPending();
            return;
        }
        pageLayer = new FrameLayout(this);
        stage.addView(pageLayer, new FrameLayout.LayoutParams(MATCH, MATCH));
        navLayer = new FrameLayout(this);
        navLayer.setElevation(dp(10));
        int height = 66 + Math.max(0, Math.round((getResources().getConfiguration().fontScale - 1) * 24));
        navLayer.setBackground(kit.stroke(kit.glass, kit.dark ? kit.line : Color.WHITE, 1, 40));
        navLayer.setClipToOutline(true);
        if (kit.dark) navLayer.setForeground(kit.stroke(Color.TRANSPARENT, kit.line, 1, 40));
        dockBackdrop = new DockBackdrop(this, pageLayer, kit.bg, kit.dark ? 0xCC171719 : 0xDEFFFFFF);
        navLayer.addView(dockBackdrop, new FrameLayout.LayoutParams(MATCH, MATCH));
        FrameLayout.LayoutParams shell = new FrameLayout.LayoutParams(MATCH, dp(height), Gravity.BOTTOM);
        shell.setMargins(dp(14), 0, dp(14), 0);
        stage.addView(navLayer, shell);
        navPill = new View(this);
        navPill.setBackground(kit.round(kit.accentWash, 23));
        navLayer.addView(navPill, new FrameLayout.LayoutParams(dp(60), dp(height - 20), Gravity.LEFT | Gravity.CENTER_VERTICAL));
        navRow = kit.row();
        kit.pad(navRow, 6, 0, 6, 0);
        navLayer.addView(navRow, new FrameLayout.LayoutParams(MATCH, MATCH));
        navItems = new LinearLayout[TABS.length];
        for (int i = 0; i < TABS.length; i++) {
            final int destination = i;
            LinearLayout tabTarget = kit.column();
            tabTarget.setGravity(Gravity.CENTER);
            tabTarget.setContentDescription(TABS[i]);
            kit.action(tabTarget, () -> selectTab(destination));
            navRow.addView(tabTarget, new LinearLayout.LayoutParams(0, MATCH, 1));
            navItems[i] = tabTarget;
        }
        navLayer.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft) movePill(false);
        });
        updateTabs(false);
        renderDashboardPage(0);
    }

    private float swipeX, swipeY;
    private boolean trackingSwipe;

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        int action = event.getActionMasked();
        if (action == android.view.MotionEvent.ACTION_DOWN && screen == Screen.DASHBOARD && pageLayer != null) {
            swipeX = event.getX();
            swipeY = event.getY();
            int[] dockPosition = new int[2];
            navLayer.getLocationOnScreen(dockPosition);
            trackingSwipe = swipeX > dp(26) && swipeX < root.getWidth() - dp(26) && event.getRawY() < dockPosition[1];
        } else if (action == android.view.MotionEvent.ACTION_UP && trackingSwipe) {
            trackingSwipe = false;
            float sideways = event.getX() - swipeX;
            if (Math.abs(sideways) > dp(88) && Math.abs(sideways) > 1.6f * Math.abs(event.getY() - swipeY)) {
                int next = tab + (sideways > 0 ? 1 : -1);
                if (next >= 0 && next < TABS.length) {
                    android.view.MotionEvent cancel = android.view.MotionEvent.obtain(event);
                    cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    selectTab(next);
                    return true;
                }
            }
        } else if (action == android.view.MotionEvent.ACTION_CANCEL
                || action == android.view.MotionEvent.ACTION_POINTER_DOWN) {
            trackingSwipe = false;
        }
        return super.dispatchTouchEvent(event);
    }

    private void selectTab(int destination) {
        if (tab == destination) {
            if (pageScroll != null) pageScroll.smoothScrollTo(0, 0);
            return;
        }
        if (pageScroll != null) scrollOffsets[tab] = pageScroll.getScrollY();
        int old = tab;
        tab = destination;
        if (screen != Screen.DASHBOARD) {
            show(Screen.DASHBOARD);
            return;
        }
        renderDashboardPage(destination > old ? -1 : 1);
        updateTabs(true);
        updateBackCallback();
    }

    private void updateTabs(boolean animate) {
        for (int i = 0; i < navItems.length; i++) {
            LinearLayout item = navItems[i];
            item.removeAllViews();
            boolean selected = i == tab;
            int foreground = selected ? kit.accentInk : kit.weak;
            item.setSelected(selected);
            item.addView(new LineIcon(this, TAB_ICONS[i], foreground), new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView caption = kit.center(TABS[i], 11, foreground, true);
            caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            item.addView(caption, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        navRow.post(() -> movePill(animate));
    }

    private void movePill(boolean animate) {
        if (navLayer == null || navItems == null || screen != Screen.DASHBOARD) return;
        LinearLayout item = navItems[tab];
        if (item.getWidth() == 0) return;
        int width = Math.max(dp(44), Math.min(item.getWidth() - dp(5), dp(tab == 0 ? 65 : 57)));
        if (navPill.getLayoutParams().width != width) {
            ViewGroup.LayoutParams lp = navPill.getLayoutParams();
            lp.width = width;
            navPill.setLayoutParams(lp);
        }
        float x = item.getLeft() + (item.getWidth() - width) / 2f;
        navPill.animate().cancel();
        if (animate) navPill.animate().translationX(x).setDuration(235).start();
        else navPill.setTranslationX(x);
    }

    private void renderDashboardPage(int direction) {
        pageLayer.removeAllViews();
        int margin = 20;
        int navClearance = 88 + Math.max(0, Math.round((getResources().getConfiguration().fontScale - 1) * 24));
        LinearLayout content = scroller(pageLayer, margin, navClearance);
        ScrollView current = pageScroll;
        View title = kit.header(TABS[tab], false, this::menu, null);
        kit.add(content, title);
        LinearLayout folded = kit.header(TABS[tab], false, this::menu, null);
        ((TextView) folded.getChildAt(0)).setTextSize(21);
        folded.setMinimumHeight(dp(57));
        folded.setBackgroundColor(kit.bg);
        folded.setElevation(dp(2));
        kit.pad(folded, 20, 4, 20, 3);
        folded.setAlpha(0f);
        folded.setVisibility(View.INVISIBLE);
        pageLayer.addView(folded, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP));
        if (busy) {
            // A thin, quiet line while the figures are being fetched again.
            ProgressBar line = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            line.setIndeterminate(true);
            line.setElevation(dp(3));
            pageLayer.addView(line, new FrameLayout.LayoutParams(MATCH, dp(2), Gravity.TOP));
        }
        kit.gap(content, 6);
        switch (tab) {
            case 0: new HomeScreen(this, kit, this).build(content); break;
            case 1: new PlanScreen(this, kit, this).build(content); break;
            case 2: new ServicesScreen(this, kit, this).build(content); break;
            case 3: new MoreScreen(this, kit, this).build(content); break;
            default: throw new IllegalStateException("Unknown tab");
        }
        // The moving title is gone by 36dp and the pinned one starts at 38dp, so the two never overlap.
        current.setOnScrollChangeListener((view, sx, sy, ox, oy) -> {
            float titleAlpha = Math.max(0f, 1f - sy / (float) dp(36));
            title.setAlpha(titleAlpha);
            float foldedProgress = Math.max(0f, Math.min(1f, (sy - dp(38)) / (float) dp(18)));
            boolean visible = foldedProgress > 0f;
            folded.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
            folded.setAlpha(foldedProgress);
            folded.setTranslationY(-dp(6) * (1 - foldedProgress));
            title.setImportantForAccessibility(visible ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            if (dockBackdrop != null) dockBackdrop.contentScrolled();
        });
        if (dockBackdrop != null) dockBackdrop.setPageContent(content);
        int saved = scrollOffsets[tab];
        if (saved > 0) current.post(() -> current.scrollTo(0, saved));
        if (direction == 0 && dockBackdrop != null) dockBackdrop.setPageMoving(false);
        if (direction != 0) {
            current.setTranslationX(dp(40) * direction);
            current.setAlpha(0.72f);
            if (dockBackdrop != null) dockBackdrop.setPageMoving(true);
            current.animate().translationX(0).alpha(1).setDuration(220).withEndAction(() -> {
                if (dockBackdrop != null && current == pageScroll) dockBackdrop.setPageMoving(false);
            }).start();
        }
    }

    private void menu(View anchor) {
        LinearLayout items = kit.column();
        View dim = new View(this);
        dim.setBackgroundColor(0x4D000000);
        stage.addView(dim, new FrameLayout.LayoutParams(MATCH, MATCH));
        dim.setElevation(dp(14));
        items.setBackground(kit.round(kit.card, 24));
        items.setClipToOutline(true);
        kit.pad(items, 0, 7, 0, 7);
        PopupWindow popup = new PopupWindow(items, dp(190), WRAP, true);
        popup.setBackgroundDrawable(kit.round(kit.card, 24));
        popup.setElevation(dp(14));
        popup.setOnDismissListener(() -> stage.removeView(dim));
        menuItem(items, popup, "مظهر التطبيق", this::themePicker);
        menuItem(items, popup, "المساعدة والخصوصية", this::showPrivacy);
        menuItem(items, popup, "عن التطبيق والإصدار", this::showAbout);
        menuItem(items, popup, "تسجيل الخروج", this::confirmSignOut);
        popup.showAsDropDown(anchor, 0, dp(5), Gravity.LEFT);
    }

    private void menuItem(LinearLayout items, PopupWindow menu, String label, Runnable callback) {
        TextView item = kit.text(label, 15, kit.ink, false);
        item.setMinHeight(dp(47));
        kit.pad(item, 18, 5, 18, 5);
        kit.action(item, () -> { menu.dismiss(); callback.run(); });
        kit.add(items, item);
    }

    private void message(String heading, String description) {
        final android.app.Dialog dialog = new android.app.Dialog(this);
        LinearLayout box = kit.column();
        box.setBackground(kit.round(kit.card, 28));
        kit.pad(box, 22, 20, 22, 16);
        kit.add(box, kit.text(heading, 20, kit.ink, true));
        kit.gap(box, 9);
        kit.add(box, kit.text(description, 14, kit.weak, false));
        kit.gap(box, 16);
        kit.add(box, kit.pill("حسنًا", kit.soft, kit.ink, 46, 40, dialog::dismiss));
        dialog.setContentView(box);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setDimAmount(0.40f);
            dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(44), dp(380)), WRAP);
        }
    }

    // ---- Sign-in flow -------------------------------------------------------------------

    @Override public void onSubmit() {
        if (busy) return;
        String phone = phoneValue == null ? "" : phoneValue.trim();
        if (!phone.matches("01\\d{9}")) {
            signInFailure = LoginError.NUMBER;
            show(Screen.SIGN_IN);
            return;
        }
        if (passwordValue == null || passwordValue.isEmpty()) {
            signInFailure = LoginError.PASSWORD;
            show(Screen.SIGN_IN);
            return;
        }
        if (DemoData.enabled()) {
            // Debug builds only: the screens are exercised with fixtures, never in a release build.
            tab = 0;
            show(Screen.DASHBOARD);
            return;
        }
        final String password = passwordValue;
        busy = true;
        signInFailure = null;
        show(Screen.SIGN_IN);
        io.execute(() -> {
            VodafoneClient.Result result = client.signIn(phone, password);
            runOnUiThread(() -> {
                busy = false;
                if (result.ok()) {
                    account = result.account;
                    credentials = result.credentials;
                    passwordValue = "";
                    if (remember) saveSession(result.credentials);
                    else sessions.clear();
                    cache.save(result.account);
                    tab = 0;
                    show(Screen.DASHBOARD);
                } else {
                    // A wrong password is the only failure that clears what was typed; a network or
                    // server failure keeps it so the person can just press the button again.
                    if (result.error != LoginError.NETWORK && result.error != LoginError.SERVER
                            && result.error != LoginError.SESSION) {
                        passwordValue = "";
                    }
                    signInFailure = result.error;
                    lastDiagnostics = result.diagnostics;
                    show(Screen.SIGN_IN);
                    if (result.error == LoginError.BLOCKED) {
                        // The edge refused the app's own requests: sign in through the site's own page.
                        openBrowserSignIn();
                    }
                }
            });
        });
    }

    /** Reads the figures again with the session already on this phone. */
    private void refreshNow() {
        if (DemoData.enabled()) {
            show(Screen.DASHBOARD);
            return;
        }
        Credentials session = credentials != null ? credentials : savedSession();
        if (session == null) {
            show(Screen.SIGN_IN);
            return;
        }
        refreshAccount(session);
    }

    private void refreshAccount(Credentials session) {
        busy = true;
        signInFailure = null;
        if (screen == Screen.DASHBOARD) rebuild();
        io.execute(() -> {
            VodafoneClient.Result result = client.refresh(session);
            runOnUiThread(() -> {
                busy = false;
                if (result.ok()) {
                    account = result.account;
                    credentials = result.credentials;
                    if (remember) saveSession(result.credentials);
                    cache.save(result.account);
                    show(Screen.DASHBOARD);
                    return;
                }
                signInFailure = result.error;
                lastDiagnostics = result.diagnostics;
                if (result.error == LoginError.PASSWORD) {
                    // The session itself is gone: there is nothing left to read with it.
                    sessions.clear();
                    cache.clear();
                    account = null;
                    credentials = null;
                    show(Screen.SIGN_IN);
                    return;
                }
                // Anything else keeps the figures already on screen and says the refresh did not land.
                if (account == null) show(Screen.SIGN_IN);
                else show(Screen.DASHBOARD);
            });
        });
    }

    private void signOut() {
        sessions.clear();
        cache.clear();
        VodafoneClient.forgetSession();
        account = null;
        credentials = null;
        passwordValue = "";
        signInFailure = null;
        lastDiagnostics = null;
        show(Screen.SIGN_IN);
    }

    private String errorMessage(LoginError error) {
        switch (error) {
            case NUMBER: return "اكتب رقم موبايل صحيح من 11 رقم، زي 01012345678.";
            case PASSWORD: return "الرقم أو كلمة المرور مش صح. جرب تاني.";
            case NETWORK: return "مفيش اتصال بالإنترنت. اتأكد من الشبكة وجرب تاني.";
            case SERVER: return "ڤودافون مش بترد دلوقتي. جرب بعد شوية.";
            case BLOCKED: return "حماية موقع ڤودافون رفضت الطلب من التطبيق. ده مش خطأ في الرقم أو كلمة المرور.";
            case SESSION: return "جلسة الدخول مع الموقع ضاعت قبل ما تكمل. جرب تدخل تاني.";
            case SITE:
            default: return "صفحة ڤودافون اتغيرت ومش قادرين نقرا بياناتك دلوقتي.";
        }
    }

    private void showDiagnostics() {
        if (lastDiagnostics == null) return;
        String text = lastDiagnostics.render();
        TextView body = kit.text(text, 12, kit.ink, false);
        body.setTextDirection(View.TEXT_DIRECTION_LTR);
        body.setTextIsSelectable(true);
        int pad = dp(18);
        body.setPadding(pad, dp(12), pad, dp(6));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        new AlertDialog.Builder(this)
                .setTitle("تفاصيل محاولة الدخول")
                .setView(scroll)
                .setPositiveButton("نسخ", (dialog, which) -> {
                    android.content.ClipboardManager clipboard =
                            (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("تفاصيل الدخول", text));
                    }
                })
                .setNegativeButton("تمام", null)
                .show();
    }

    /** The session to refresh with: the one in memory, otherwise the line the store holds. */
    private Credentials savedSession() {
        SavedLine line = sessions.active();
        if (line == null) return null;
        return new Credentials(line.getPhone(), line.getAccessToken(), line.getRefreshToken(), line.getExpiresAt());
    }

    /** Keeps a session so the next launch refreshes instead of asking for the password again. */
    private void saveSession(Credentials fresh) {
        if (fresh == null) {
            sessions.clear();
            return;
        }
        SavedLine current = sessions.active();
        sessions.saveLine(new SavedLine(
                fresh.phone,
                current == null ? "خطي" : current.getLabel(),
                fresh.phone,
                fresh.accessToken,
                fresh.refreshToken,
                fresh.expiresAt,
                current == null ? LineType.FLEX : current.getLineType(),
                System.currentTimeMillis()));
    }

    /** The site's own page in a WebView, for when the edge refuses the app's plain requests. */
    private void openBrowserSignIn() {
        if (browserDialog != null) return;
        browserFallback = new VodafoneWebFallback(this, phoneValue, new VodafoneWebFallback.Listener() {
            @Override public void onAccount(AccountSnapshot found) {
                closeBrowserSignIn();
                account = found;
                cache.save(found);
                signInFailure = null;
                tab = 0;
                show(Screen.DASHBOARD);
            }

            @Override public void onProblem(String problem) {
                message("الدخول عبر متصفح التطبيق", problem);
            }
        }, sessions, session -> {
            // The page sign-in captured a session: keep it so a refresh works without signing in again.
            credentials = session;
            signInFailure = null;
        });
        LinearLayout box = kit.column();
        box.setBackgroundColor(kit.bg);
        LinearLayout bar = kit.row();
        kit.pad(bar, 16, 12, 16, 12);
        kit.addInline(bar, kit.text("الدخول عبر متصفح التطبيق", 16, kit.ink, true));
        kit.stretch(bar);
        bar.addView(kit.pill("إغلاق", kit.soft, kit.ink, 38, 19, this::closeBrowserSignIn));
        kit.add(box, bar);
        TextView hint = kit.text("سجّل دخولك هنا زي الموقع بالظبط. التطبيق هيقرأ بيانات حسابك أول ما الصفحة تفتحها، "
                + "وكلمة المرور بتتكتب على صفحة ڤودافون نفسها.", 12, kit.weak, false);
        kit.pad(hint, 16, 0, 16, 10);
        kit.add(box, hint);
        box.addView(browserFallback.view(), new LinearLayout.LayoutParams(MATCH, MATCH));
        browserDialog = new android.app.Dialog(this);
        browserDialog.setContentView(box);
        browserDialog.setCancelable(true);
        browserDialog.setOnDismissListener(dialog -> {
            if (browserFallback != null) {
                browserFallback.destroy();
                browserFallback = null;
            }
            browserDialog = null;
        });
        browserDialog.show();
        if (browserDialog.getWindow() != null) {
            browserDialog.getWindow().setLayout(MATCH, MATCH);
            browserDialog.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        }
        browserFallback.load();
    }

    private void closeBrowserSignIn() {
        if (browserDialog != null) browserDialog.dismiss();
    }

    // ---- Host callbacks for the screens ------------------------------------------------

    @Override public boolean busy() { return busy; }

    @Override public String phone() { return phoneValue; }

    @Override public String password() { return passwordValue; }

    @Override public boolean remember() { return remember; }

    @Override public String failureMessage() { return signInFailure == null ? null : errorMessage(signInFailure); }

    @Override public boolean hasDiagnostics() { return lastDiagnostics != null && !lastDiagnostics.render().isEmpty(); }

    @Override public void onPhoneChanged(String value) { phoneValue = value; }

    @Override public void onPasswordChanged(String value) { passwordValue = value; }

    @Override public void onRememberChanged(boolean value) { remember = value; }

    @Override public void onBrowserSignIn() { openBrowserSignIn(); }

    @Override public void onForgotPassword() { openSite(SITE_PORTAL, "نسيت كلمة المرور؟"); }

    @Override public void onSignUp() { openSite(SITE_PORTAL, "تسجيل حساب جديد"); }

    @Override public void onShowDiagnostics() { showDiagnostics(); }

    @Override public AccountSnapshot account() { return shownAccount(); }

    @Override public String readingAge() { return relativeAge(shownAccount().getReadAtMillis()); }

    @Override public void onRefresh() { refreshNow(); }

    @Override public void onNearestStore() { openNearestStore(); }

    @Override public void onOpenSite() { openInApp("/spa/myHome", "حسابي على موقع ڤودافون"); }

    @Override public void onOpenSitePage(String path, String title) {
        openInApp(path, title);
    }

    @Override public void onCharge() { openInApp("/spa/recharge", "شحن الرصيد"); }

    // This button is on the plan tab itself, so switching tabs did nothing when it was tapped.
    @Override public void onManagePlan() { openInApp("/spa/myHome", "إدارة الباقة"); }

    @Override public void onAccountDetails() {
        message("حسابي", "الأرقام دي جاية من حسابك على ڤودافون زي ما هي في الداشبورد.");
    }

    @Override public void onAppearance() { themePicker(); }

    @Override public void onPrivacy() { showPrivacy(); }

    @Override public void onAbout() { showAbout(); }

    @Override public void onSignOut() { confirmSignOut(); }

    @Override public String version() { return "v" + BuildConfig.VERSION_NAME; }

    // ---- Small helpers -----------------------------------------------------------------

    /** Anything that writes to the account happens on the operator's own site, in the browser. */
    private void openSite(String url, String label) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException noBrowser) {
            message(label, "مفيش متصفح على الجهاز يفتح موقع ڤودافون. افتح " + url + " من أي متصفح.");
        }
    }

    private void openNearestStore() { openInApp("/spa/storeLocator", "محدد الفروع"); }

    private void confirmSignOut() {
        new AlertDialog.Builder(this, kit.dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle("تسجيل الخروج")
                .setMessage("هل تريد تسجيل الخروج؟ هتحتاج تدخل رقمك وكلمة المرور تاني.")
                .setPositiveButton("تسجيل الخروج", (dialog, which) -> signOut())
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void showAbout() {
        message("My Vodafone", "تطبيق غير رسمي لعرض بيانات حسابك في ڤودافون مصر. بيسجّل الدخول على موقع "
                + "ڤودافون الرسمي ويقرأ بيانات حسابك الحقيقية، ومش بينفّذ أي عملية على حسابك. "
                + "الإصدار " + BuildConfig.VERSION_NAME + ".");
    }

    private void showPrivacy() {
        message("المساعدة والخصوصية", "ادخل برقم موبايلك وكلمة المرور بتاعة حسابك في ڤودافون. بيانات الدخول "
                + "بتروح لموقع ڤودافون بس، وكلمة المرور مش بتتخزن على الجهاز. التطبيق بيحفظ توكن الجلسة "
                + "مشفّر بمفتاح في الجهاز، وبيتمسح لما تسجّل الخروج. أي عملية على حسابك بتتعمل من موقع "
                + "ڤودافون في المتصفح.");
    }

    private void themePicker() {
        String[] options = {"حسب النظام", "فاتح", "غامق"};
        int selected = getSharedPreferences("display", MODE_PRIVATE).getInt("appearance", 0);
        AlertDialog dialog = new AlertDialog.Builder(this, kit.dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle("مظهر التطبيق")
                .setSingleChoiceItems(options, selected, (window, item) -> {
                    window.dismiss();
                    getSharedPreferences("display", MODE_PRIVATE).edit().putInt("appearance", item).apply();
                    recreate();
                }).setNegativeButton("إلغاء", null).create();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        }
    }

    /** How old the reading on screen is, so a cached copy is never passed off as live. */
    private static String relativeAge(long readAtMillis) {
        if (readAtMillis <= 0) return "—";
        long age = Math.max(0, System.currentTimeMillis() - readAtMillis);
        if (age < 60_000L) return "دلوقتي";
        if (age < 3_600_000L) return (age / 60_000L) + " دقيقة";
        if (age < 86_400_000L) return (age / 3_600_000L) + " ساعة";
        return (age / 86_400_000L) + " يوم";
    }

    private int dp(float value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }
}
