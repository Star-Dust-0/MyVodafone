package io.github.stardust.myvodafone;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Insets;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.os.Build;
import android.window.OnBackInvokedDispatcher;
import android.window.OnBackInvokedCallback;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;
import io.github.stardust.myvodafone.data.Account;
import io.github.stardust.myvodafone.data.Credentials;
import io.github.stardust.myvodafone.data.LoginError;
import io.github.stardust.myvodafone.data.SessionStore;
import io.github.stardust.myvodafone.data.VodafoneClient;

/** Native Arabic account client: signs in to the operator's own site and shows the figures it reports. */
public final class MainActivity extends Activity {
    private enum Screen { SIGN_IN, OTP, DASHBOARD, SETTINGS }
    private static final String[] TABS = {"الرئيسية", "الباقة", "التقارير", "المزيد"};
    private static final String[] TAB_ICONS = {"home", "mobile", "bars", "menu"};
    private static final String[] PLANS = {"فليكس", "إنترنت", "DSL", "خط الداتا", "التجوال"};
    private static final String SAMPLE_PLAN = "فليكس 70";
    private static final String SAMPLE_NUMBER = "01X XXX XXXX";
    private static final int REMAINING = 2849, TOTAL = 2850;
    private static final String SAMPLE_RENEWAL = "20 يناير 2027";
    private static final String SAMPLE_BALANCE = "5.0";
    private static final String SAMPLE_CODE = "13572468";
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private FrameLayout root, stage;
    private Screen screen = Screen.SIGN_IN;
    private int tab, planSelection;
    private int bg, card, glass, ink, weak, soft, line, accent, onAccent, accentInk, accentWash;
    private boolean dark, remember = true, reveal;
    private Typeface arabicRegular, arabicBold;
    private String requestedReport;
    private long expiry;
    private CountDownTimer countdown;
    private ScrollView pageScroll;
    private final int[] scrollOffsets = new int[4];
    private final java.util.concurrent.ExecutorService io = java.util.concurrent.Executors.newSingleThreadExecutor();
    private SessionStore sessions;
    private VodafoneClient client;
    private Account account;
    private Credentials credentials;
    private LoginError signInFailure;
    private VodafoneClient.Diagnostics lastDiagnostics;
    private boolean busy;
    private String phoneValue = "", passwordValue = "";
    private EditText phoneInput, passwordInput;

    @Override protected void attachBaseContext(Context base) {
        int appearance = base.getSharedPreferences("display", MODE_PRIVATE).getInt("appearance", 0);
        if (appearance == 0) { super.attachBaseContext(base); return; }
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (appearance == 2 ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        super.attachBaseContext(base.createConfigurationContext(config));
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        arabicRegular = loadArabicFont(R.font.noto_arabic_regular);
        arabicBold = loadArabicFont(R.font.noto_arabic_bold);
        if (saved != null) {
            screen = Screen.valueOf(saved.getString("screen", Screen.SIGN_IN.name()));
            tab = saved.getInt("tab");
            planSelection = saved.getInt("plan");
            requestedReport = saved.getString("report");
            expiry = saved.getLong("expiry");
            remember = saved.getBoolean("remember");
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
        sessions = new SessionStore(this);
        client = new VodafoneClient();
        Credentials restored = saved == null ? sessions.load() : null;
        if (restored != null) {
            credentials = restored;
            phoneValue = restored.phone;
            screen = Screen.DASHBOARD;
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
        out.putInt("plan", planSelection);
        out.putString("report", requestedReport);
        out.putLong("expiry", expiry);
        out.putBoolean("remember", remember);
    }

    @Override protected void onDestroy() {
        io.shutdownNow();
        finishCountdown();
        if (Build.VERSION.SDK_INT >= 33 && callbackRegistered) getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(platformBack);
        super.onDestroy();
    }

    private void goBack() {
        if (screen == Screen.OTP) {
            show(requestedReport != null ? Screen.DASHBOARD : Screen.SIGN_IN);
        } else if (screen == Screen.SETTINGS) {
            show(Screen.DASHBOARD);
        } else if (screen == Screen.DASHBOARD && tab != 0) {
            selectTab(0);
        } else if (screen == Screen.DASHBOARD) {
            show(Screen.SIGN_IN);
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
        finishCountdown();
        pageScroll = null;
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = color(R.color.vf_bg); card = color(R.color.vf_card); glass = color(R.color.vf_glass);
        ink = color(R.color.vf_text); weak = color(R.color.vf_muted); soft = color(R.color.vf_soft);
        line = color(R.color.vf_stroke); accent = color(R.color.vf_primary); onAccent = color(R.color.vf_on_primary);
        accentInk = color(R.color.vf_accent_text); accentWash = color(R.color.vf_tint);
        root = new FrameLayout(this);
        root.setBackgroundColor(bg);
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
        switch (screen) {
            case SIGN_IN: signIn(); break;
            case OTP: otp(); break;
            case DASHBOARD: dashboard(); break;
            case SETTINGS: settings(); break;
        }
        root.requestFocus();
        root.post(this::applySystemBarAppearance);
        updateBackCallback();
    }

    private void applySystemBarAppearance() {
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
        if (android.os.Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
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

    private void signIn() {
        LinearLayout content = scroller(stage, 20, 18);
        int signTop = Math.min(104, Math.max(40, getResources().getConfiguration().screenHeightDp / 8));
        gap(content, signTop);
        LinearLayout brand = row();
        pad(brand, 0, 0, 0, 0);
        FrameLayout mark = new FrameLayout(this);
        mark.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(54)));
        mark.setBackground(round(accent, 28));
        android.widget.ImageView logo = new android.widget.ImageView(this);
        logo.setImageResource(R.drawable.ic_signin_mark);
        logo.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        mark.addView(logo, new FrameLayout.LayoutParams(dp(31), dp(31), Gravity.CENTER));
        mark.setClipToOutline(true);
        brand.addView(mark);
        hgap(brand, 12);
        LinearLayout wordmark = column();
        add(wordmark, text("My Vodafone", 18, ink, true));
        gap(wordmark, 2);
        add(wordmark, text("حسابك في ڤودافون مصر", 12, weak, false));
        brand.addView(wordmark, new LinearLayout.LayoutParams(0, WRAP, 1));
        add(content, brand);
        gap(content, 43);
        add(content, text("تسجيل الدخول", 31, ink, true));
        gap(content, 5);
        add(content, text("ادخل برقم موبايلك وكلمة المرور بتاعة حسابك.", 14, weak, false));
        gap(content, 36);
        add(content, inputField("رقم الموبايل", phoneValue, false));
        gap(content, 15);
        add(content, inputField("كلمة المرور", passwordValue, true));
        gap(content, 10);
        LinearLayout options = row();
        DemoSwitch toggle = new DemoSwitch(this, accent, soft, remember);
        toggle.setContentDescription("تذكرني");
        toggle.onChange = state -> remember = state;
        options.addView(toggle, new LinearLayout.LayoutParams(dp(53), dp(48)));
        hgap(options, 2);
        TextView rememberLabel = text("تذكرني", 14, ink, true);
        rememberLabel.setOnClickListener(v -> toggle.toggle());
        options.addView(rememberLabel);
        stretch(options);
        options.addView(link("نسيت كلمة المرور؟", () -> unavailable("نسيت كلمة المرور؟")));
        add(content, options);
        if (signInFailure != null) {
            gap(content, 12);
            add(content, errorNote(errorMessage(signInFailure)));
            if (lastDiagnostics != null && !lastDiagnostics.steps.isEmpty()) {
                gap(content, 4);
                TextView details = link("تفاصيل المحاولة", this::showDiagnostics);
                details.setTextSize(12);
                add(content, details);
            }
        }
        gap(content, 14);
        TextView submit = button(busy ? "بيدخل…" : "دخول", true, this::submit);
        if (busy) submit.setEnabled(false);
        add(content, submit);
        gap(content, 13);
        TextView signup = center("معندكش حساب؟ تسجيل حساب جديد", 14, accentInk, true);
        action(signup, () -> unavailable("تسجيل حساب جديد"));
        signup.setMinHeight(dp(42));
        add(content, signup);
        gap(content, 64);
        add(content, note("shield", "تطبيق غير رسمي. بيانات الدخول بتروح لڤودافون بس، والتطبيق بيقرأ حسابك ومش بيعدل فيه."));
    }

    private LinearLayout inputField(String title, String value, boolean secret) {
        LinearLayout field = column();
        TextView label = text(title, 13, weak, true);
        pad(label, 4, 0, 4, 6);
        add(field, label);
        LinearLayout box = row();
        box.setBackground(round(soft, 18));
        box.setMinimumHeight(dp(56));
        pad(box, 16, 7, 16, 7);
        EditText input = new EditText(this);
        input.setText(value == null ? "" : value);
        input.setTextSize(15);
        input.setTextColor(ink);
        input.setHintTextColor(weak);
        input.setBackground(null);
        input.setPadding(0, 0, 0, 0);
        input.setSingleLine(true);
        input.setImeOptions(secret ? android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                : android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        if (secret) {
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            passwordInput = input;
        } else {
            input.setInputType(InputType.TYPE_CLASS_PHONE);
            input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(11)});
            input.setTextDirection(View.TEXT_DIRECTION_LTR);
            phoneInput = input;
        }
        input.setTypeface(arabicRegular);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                if (secret) passwordValue = s.toString();
                else phoneValue = s.toString();
            }
        });
        box.addView(input, new LinearLayout.LayoutParams(0, WRAP, 1));
        if (secret) {
            FrameLayout control = iconBubble("eye", Color.TRANSPARENT, weak, 36, 13);
            control.setContentDescription("إظهار أو إخفاء كلمة المرور");
            action(control, () -> {
                reveal = !reveal;
                input.setInputType(InputType.TYPE_CLASS_TEXT | (reveal
                        ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                input.setSelection(input.getText().length());
            });
            box.addView(control);
        }
        add(field, box);
        return field;
    }

    private void submit() {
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
        if (BuildConfig.FIXTURE_LOGIN) {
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
                    if (remember) sessions.save(result.credentials);
                    else sessions.clear();
                    tab = 0;
                    show(Screen.DASHBOARD);
                } else {
                    passwordValue = "";
                    signInFailure = result.error;
                    lastDiagnostics = result.diagnostics;
                    show(Screen.SIGN_IN);
                }
            });
        });
    }

    private void refreshAccount(Credentials session) {
        io.execute(() -> {
            VodafoneClient.Result result = client.refresh(session);
            runOnUiThread(() -> {
                if (result.ok()) {
                    account = result.account;
                    credentials = result.credentials;
                    if (remember) sessions.save(result.credentials);
                    show(Screen.DASHBOARD);
                } else {
                    account = null;
                    signInFailure = result.error;
                    lastDiagnostics = result.diagnostics;
                    if (result.error == LoginError.PASSWORD) sessions.clear();
                    show(Screen.SIGN_IN);
                }
            });
        });
    }

    private void signOut() {
        sessions.clear();
        account = null;
        credentials = null;
        passwordValue = "";
        signInFailure = null;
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
        TextView body = text(text, 12, ink, false);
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

    private TextView errorNote(String message) {
        TextView view = text(message, 13, accentInk, false);
        view.setBackground(round(accentWash, 14));
        pad(view, 14, 12, 14, 12);
        return view;
    }

    private void beginVerification(String report) {
        requestedReport = report;
        expiry = SystemClock.elapsedRealtime() + 60_000;
        show(Screen.OTP);
    }

    private void otp() {
        LinearLayout content = scroller(stage, 20, 20);
        add(content, header("تأكيد رقمك", true, null));
        gap(content, 56);
        centeredView(content, iconBubble("lock", accentWash, accentInk, 74, 26));
        gap(content, 24);
        add(content, center("كود التحقق", 26, ink, true));
        gap(content, 10);
        add(content, center("مافيش رسالة SMS. استخدم الكود التجريبي:", 14, weak, false));
        TextView sample = center(SAMPLE_CODE, 15, ink, true);
        sample.setTextDirection(View.TEXT_DIRECTION_LTR);
        add(content, sample);
        gap(content, 40);

        FrameLayout inputFrame = new FrameLayout(this);
        inputFrame.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout cells = row();
        cells.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        cells.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        TextView[] digits = new TextView[8];
        for (int i = 0; i < digits.length; i++) {
            if (i > 0) hgap(cells, 5);
            digits[i] = center("", 19, ink, true);
            digits[i].setBackground(stroke(i == 0 ? bg : soft, i == 0 ? accent : soft, i == 0 ? 2 : 1, 15));
            cells.addView(digits[i], new LinearLayout.LayoutParams(0, dp(51), 1));
        }
        inputFrame.addView(cells, new FrameLayout.LayoutParams(MATCH, WRAP));
        EditText code = new EditText(this);
        code.setSingleLine(true);
        code.setInputType(InputType.TYPE_CLASS_NUMBER);
        code.setTextDirection(View.TEXT_DIRECTION_LTR);
        code.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        code.setContentDescription("كود التحقق التجريبي، 8 أرقام من اليسار إلى اليمين");
        code.setSaveEnabled(false);
        code.setCursorVisible(false);
        code.setSelectAllOnFocus(false);
        code.setTextColor(Color.TRANSPARENT);
        code.setBackgroundColor(Color.TRANSPARENT);
        code.setPadding(0, 0, 0, 0);
        if (android.os.Build.VERSION.SDK_INT >= 26) code.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        inputFrame.addView(code, new FrameLayout.LayoutParams(MATCH, dp(51)));
        add(content, inputFrame);
        gap(content, 14);
        LinearLayout timerRow = row();
        TextView timer = text("", 13, weak, false);
        timer.setTypeface(arabicRegular);
        timerRow.addView(timer);
        stretch(timerRow);
        TextView resend = link("إعادة إرسال الكود", () -> {
            expiry = SystemClock.elapsedRealtime() + 60_000;
            code.setText("");
            startCountdown(timer, (TextView) timerRow.getChildAt(2));
        });
        timerRow.addView(resend);
        add(content, timerRow);
        TextView feedback = text("", 13, accentInk, true);
        feedback.setVisibility(View.GONE);
        add(content, feedback);
        gap(content, 14);
        TextView confirm = button("تأكيد", true, () -> {
            String typed = normalize(code.getText());
            if (SystemClock.elapsedRealtime() >= expiry || !SAMPLE_CODE.equals(typed)) {
                feedback.setText(SystemClock.elapsedRealtime() >= expiry ? "انتهى الوقت. جدّد الكود التجريبي." : "راجع الكود التجريبي المكتوب فوق.");
                feedback.setVisibility(View.VISIBLE);
                return;
            }
            String pending = requestedReport;
            show(Screen.DASHBOARD);
            if (pending != null) message(pending, "التقارير التفصيلية مش متاحة في العرض التجريبي. مافيش بيانات حساب حقيقية هنا.");
        });
        add(content, confirm);
        gap(content, 27);
        add(content, note("info", "الكود ده للعرض بس. التطبيق مش بيبعت ولا بيطلب رسائل تحقق حقيقية."));
        code.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String normalized = normalize(s);
                for (int i = 0; i < digits.length; i++) {
                    boolean current = i == normalized.length();
                    digits[i].setText(i < normalized.length() ? String.valueOf(normalized.charAt(i)) : "");
                    digits[i].setBackground(stroke(current ? bg : soft, current ? accent : soft, current ? 2 : 1, 15));
                }
                feedback.setVisibility(View.GONE);
            }
            public void afterTextChanged(Editable s) { }
        });
        startCountdown(timer, resend);
    }

    private static String normalize(CharSequence input) {
        StringBuilder ascii = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            int digit = Character.digit(input.charAt(i), 10);
            if (digit >= 0) ascii.append(digit);
        }
        return ascii.toString();
    }

    private void finishCountdown() {
        if (countdown != null) countdown.cancel();
        countdown = null;
    }

    private void startCountdown(TextView timer, TextView resend) {
        finishCountdown();
        long remaining = Math.max(0, expiry - SystemClock.elapsedRealtime());
        resend.setEnabled(remaining == 0);
        resend.setTextColor(remaining == 0 ? accentInk : weak);
        if (remaining == 0) {
            timer.setText("انتهى الوقت");
            return;
        }
        countdown = new CountDownTimer(remaining, 250) {
            @Override public void onTick(long ms) {
                long seconds = (ms + 999) / 1000;
                timer.setText(String.format(Locale.US, "الوقت المتبقي \u2066%02d:%02d\u2069", seconds / 60, seconds % 60));
            }
            @Override public void onFinish() {
                timer.setText("انتهى الوقت");
                resend.setEnabled(true);
                resend.setTextColor(accentInk);
            }
        }.start();
    }

    private FrameLayout pageLayer, navLayer;
    private LinearLayout navRow;
    private View navPill;
    private DockBackdrop dockBackdrop;
    private LinearLayout[] navItems;

    private Account shownAccount() {
        if (account != null) return account;
        if (BuildConfig.FIXTURE_LOGIN) {
            return new Account("حساب تجريبي", SAMPLE_NUMBER, SAMPLE_PLAN, "فليكس", REMAINING, TOTAL,
                    SAMPLE_RENEWAL, 26, SAMPLE_BALANCE, "جنيه");
        }
        return null;
    }

    /** Shown when there is no live account to draw: fetching, or the last attempt failed. */
    private void dashboardPending() {
        LinearLayout content = scroller(stage, 20, 40);
        gap(content, 60);
        centeredView(content, iconBubble("lock", accentWash, accentInk, 74, 26));
        gap(content, 24);
        add(content, center(busy ? "بنجيب بيانات حسابك…" : "مش قادرين نعرض بياناتك", 24, ink, true));
        gap(content, 12);
        if (!busy && signInFailure != null) add(content, center(errorMessage(signInFailure), 14, weak, false));
        gap(content, 32);
        add(content, button("جرب تاني", true, () -> {
            Credentials session = credentials != null ? credentials : sessions.load();
            if (session == null) show(Screen.SIGN_IN);
            else refreshAccount(session);
        }));
        gap(content, 10);
        add(content, button("تسجيل الخروج", false, this::signOut));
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
        navLayer.setBackground(stroke(glass, dark ? line : Color.WHITE, 1, 40));
        navLayer.setClipToOutline(true);
        if (dark) navLayer.setForeground(stroke(Color.TRANSPARENT, line, 1, 40));
        dockBackdrop = new DockBackdrop(this, pageLayer, bg, dark ? 0xCC171719 : 0xDEFFFFFF);
        navLayer.addView(dockBackdrop, new FrameLayout.LayoutParams(MATCH, MATCH));
        FrameLayout.LayoutParams shell = new FrameLayout.LayoutParams(MATCH, dp(height), Gravity.BOTTOM);
        shell.setMargins(dp(14), 0, dp(14), 0);
        stage.addView(navLayer, shell);
        navPill = new View(this);
        navPill.setBackground(round(accentWash, 23));
        navLayer.addView(navPill, new FrameLayout.LayoutParams(dp(60), dp(height - 20), Gravity.LEFT | Gravity.CENTER_VERTICAL));
        navRow = row();
        pad(navRow, 6, 0, 6, 0);
        navLayer.addView(navRow, new FrameLayout.LayoutParams(MATCH, MATCH));
        navItems = new LinearLayout[TABS.length];
        for (int i = 0; i < TABS.length; i++) {
            final int destination = i;
            LinearLayout tabTarget = column();
            tabTarget.setGravity(Gravity.CENTER);
            tabTarget.setContentDescription(TABS[i]);
            action(tabTarget, () -> selectTab(destination));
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
            int[] pagePosition = new int[2];
            pageLayer.getLocationOnScreen(pagePosition);
            boolean planChips = tab == 1 && event.getRawY() < pagePosition[1] + dp(169);
            trackingSwipe = swipeX > dp(26) && swipeX < root.getWidth() - dp(26)
                    && event.getRawY() < dockPosition[1] && !planChips;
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
        } else if (action == android.view.MotionEvent.ACTION_CANCEL || action == android.view.MotionEvent.ACTION_POINTER_DOWN) trackingSwipe = false;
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
        if (screen != Screen.DASHBOARD) { show(Screen.DASHBOARD); return; }
        renderDashboardPage(destination > old ? -1 : 1);
        updateTabs(true);
        updateBackCallback();
    }

    private void updateTabs(boolean animate) {
        for (int i = 0; i < navItems.length; i++) {
            LinearLayout item = navItems[i];
            item.removeAllViews();
            boolean selected = i == tab;
            int foreground = selected ? accentInk : weak;
            item.setSelected(selected);
            item.addView(new LineIcon(this, TAB_ICONS[i], foreground), new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView caption = center(TABS[i], 11, foreground, true);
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
        View title = header(TABS[tab], false, this::menu);
        add(content, title);
        LinearLayout folded = header(TABS[tab], false, this::menu);
        ((TextView) folded.getChildAt(0)).setTextSize(21);
        folded.setMinimumHeight(dp(57));
        folded.setBackgroundColor(bg);
        pad(folded, 20, 4, 20, 3);
        folded.setAlpha(0f);
        folded.setVisibility(View.INVISIBLE);
        pageLayer.addView(folded, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP));
        gap(content, 6);
        switch (tab) {
            case 0: home(content); break;
            case 1: plan(content); break;
            case 2: reports(content); break;
            case 3: more(content); break;
            default: throw new IllegalStateException("Unknown tab");
        }
        ScrollView current = pageScroll;
        pageScroll.setOnScrollChangeListener((view, sx, sy, ox, oy) -> {
            float titleProgress = Math.max(0f, Math.min(1f, (sy - dp(43)) / (float) dp(33)));
            boolean visible = titleProgress > 0f;
            folded.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
            folded.setAlpha(titleProgress);
            folded.setTranslationY(-dp(8) * (1 - titleProgress));
            title.setAlpha(Math.max(0f, 1f - sy / (float) dp(65)));
            title.setImportantForAccessibility(visible ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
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

    private void home(LinearLayout content) {
        add(content, accountCard());
        gap(content, 12);
        add(content, usageCard(true));
        gap(content, 12);
        LinearLayout money = row();
        card(money);
        pad(money, 18, 15, 18, 15);
        money.setMinimumHeight(dp(112));
        LinearLayout values = column();
        add(values, text("رصيدي", 14, weak, true));
        gap(values, 7);
        LinearLayout balance = row();
        balance.setBaselineAligned(false);
        balance.addView(text(shownAccount().balance, 27, ink, true));
        hgap(balance, 6);
        balance.addView(text(shownAccount().currency.isEmpty() ? "جنيه" : shownAccount().currency, 13, weak, true));
        add(values, balance);
        money.addView(values, new LinearLayout.LayoutParams(0, WRAP, 1));
        money.addView(pill("شحن", accentWash, accentInk, 37, 68, () -> unavailable("شحن")));
        add(content, money);
        section(content, "أهم الخدمات");
        LinearLayout services = row();
        services.setGravity(Gravity.TOP);
        tile(services, "محدد الفروع", "store");
        hgap(services, 9);
        tile(services, "شارك باقتك", "group");
        hgap(services, 9);
        tile(services, "ڤودافون كاش", "wallet");
        add(content, services);
    }

    private LinearLayout accountCard() {
        LinearLayout box = row();
        card(box);
        pad(box, 16, 13, 16, 13);
        box.setMinimumHeight(dp(91));
        box.addView(iconBubble("user", soft, weak, 46, 24));
        hgap(box, 12);
        LinearLayout names = column();
        Account shown = shownAccount();
        add(names, text(shown.name == null || shown.name.isEmpty() ? "حسابي" : shown.name, 16, ink, true));
        gap(names, 4);
        TextView number = text(shown.phone, 13, weak, false);
        number.setTextDirection(View.TEXT_DIRECTION_LTR);
        add(names, number);
        box.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1));
        hgap(box, 6);
        box.addView(tag(shown.planName, accentWash, accentInk));
        hgap(box, 10);
        box.addView(new LineIcon(this, "left", weak), new LinearLayout.LayoutParams(dp(16), dp(16)));
        action(box, () -> message("حسابي", "الأرقام دي جاية من حسابك على ڤودافون زي ما هي في الداشبورد."));
        return box;
    }

    private LinearLayout usageCard(boolean home) {
        Account shown = shownAccount();
        LinearLayout box = column();
        card(box);
        pad(box, 18, 17, 18, home ? 18 : 23);
        LinearLayout header = row();
        header.addView(text(home ? "الباقة الحالية" : "الوحدات المتبقية", 13, weak, true));
        stretch(header);
        header.addView(tag(home ? shown.planName : "نظام حسابي", home ? accentWash : soft, home ? accentInk : weak));
        add(box, header);
        gap(box, 10);
        LinearLayout number = row();
        number.setGravity(Gravity.BOTTOM);
        TextView main = text(formatUnits(shown.remainingUnits), 44, ink, true);
        main.setTextDirection(View.TEXT_DIRECTION_LTR);
        number.addView(main, new LinearLayout.LayoutParams(WRAP, WRAP));
        hgap(number, 8);
        String unit = shown.unitLabel.isEmpty() ? "فليكس" : shown.unitLabel;
        TextView caption = text(home ? unit + " متبقية من " + formatUnits(shown.totalUnits)
                : "من " + formatUnits(shown.totalUnits) + " " + unit, 14, weak, true);
        pad(caption, 0, 0, 0, 7);
        number.addView(caption, new LinearLayout.LayoutParams(0, WRAP, 1));
        add(box, number);
        gap(box, 15);
        FrameLayout progress = new FrameLayout(this);
        progress.setContentDescription(formatUnits(shown.remainingUnits) + " من " + formatUnits(shown.totalUnits) + " " + unit);
        progress.setBackground(round(soft, 7));
        View fill = new View(this);
        fill.setBackground(round(accent, 7));
        progress.addView(fill, new FrameLayout.LayoutParams(0, MATCH, Gravity.START));
        progress.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int width = Math.round((r - l) * shown.progress());
            ViewGroup.LayoutParams p = fill.getLayoutParams();
            if (p.width != width) { p.width = width; fill.setLayoutParams(p); }
        });
        box.addView(progress, new LinearLayout.LayoutParams(MATCH, dp(8)));
        gap(box, 15);
        LinearLayout date = row();
        String days = String.valueOf(shown.daysToRenewal);
        date.addView(text(home ? days + " يوم على التجديد" : "التجديد بعد " + days + " يوم", 12, weak, false),
                new LinearLayout.LayoutParams(0, WRAP, 1));
        date.addView(text(shown.renewalDate, 12, ink, true));
        add(box, date);
        if (home) {
            gap(box, 23);
            add(box, planButtons(true));
        }
        return box;
    }

    private static String formatUnits(long n) { return String.format(Locale.US, "%,d", n); }

    private LinearLayout planButtons(boolean fromHome) {
        LinearLayout bar = row();
        bar.addView(button("إدارة الباقة", true, fromHome ? () -> selectTab(1) : () -> unavailable("إدارة الباقة")),
                new LinearLayout.LayoutParams(0, WRAP, 1.4f));
        hgap(bar, 8);
        bar.addView(pill("أنظمة أخرى", fromHome ? accentWash : soft, fromHome ? accentInk : ink, 50, 26, () -> unavailable("أنظمة أخرى")),
                new LinearLayout.LayoutParams(0, WRAP, 1));
        return bar;
    }

    private void plan(LinearLayout content) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout chips = row();
        scroll.addView(chips, new FrameLayout.LayoutParams(WRAP, WRAP));
        for (int i = 0; i < PLANS.length; i++) {
            if (i > 0) hgap(chips, 7);
            boolean selected = i == planSelection;
            int index = i;
            TextView chip = pill(PLANS[i], selected ? (dark ? 0xFFD00012 : accent) : soft, selected ? onAccent : weak, 44, 16, () -> {
                planSelection = index;
                scrollOffsets[1] = pageScroll == null ? 0 : pageScroll.getScrollY();
                renderDashboardPage(0);
            });
            chip.setTextSize(13);
            chip.setSelected(selected);
            pad(chip, 11, 6, 11, 6);
            chips.addView(chip, new LinearLayout.LayoutParams(WRAP, WRAP, 1));
        }
        add(content, scroll);
        gap(content, 18);
        if (planSelection != 0) {
            add(content, empty(PLANS[planSelection], "مافيش بيانات للقسم ده.", "mobile"));
            return;
        }
        Account shown = shownAccount();
        add(content, usageCard(false));
        gap(content, 12);
        LinearLayout rows = column();
        card(rows);
        listItem(rows, "mobile", "نظام الحساب", null, shown.planName, false, false, null);
        divider(rows);
        listItem(rows, "bars", "إجمالي الوحدات", null, formatUnits(shown.totalUnits), false, false, null);
        divider(rows);
        listItem(rows, "bars", "المتبقي", null, formatUnits(shown.remainingUnits), true, false, null);
        divider(rows);
        listItem(rows, "receipt", "تاريخ التجديد", null, shown.renewalDate, false, false, null);
        add(content, rows);
        gap(content, 15);
        add(content, planButtons(false));
    }

    private void reports(LinearLayout content) {
        LinearLayout notice = row();
        notice.setGravity(Gravity.TOP);
        card(notice);
        pad(notice, 17, 17, 17, 16);
        notice.addView(iconBubble("lock", accentWash, accentInk, 42, 18));
        hgap(notice, 13);
        LinearLayout words = column();
        add(words, text("محمية بكود تحقق", 16, ink, true));
        gap(words, 5);
        add(words, text("في موقع فودافون، ڤودافون بتبعت كود من 8 أرقام قبل فتح التقارير التفصيلية.", 13, weak, false));
        notice.addView(words, new LinearLayout.LayoutParams(0, WRAP, 1));
        add(content, notice);
        section(content, "تقارير المدفوعات");
        gap(content, 8);
        LinearLayout reportRows = column();
        card(reportRows);
        report(reportRows, "phone", "تفاصيل المكالمات", "كل مكالمة ومدتها وتكلفتها");
        divider(reportRows);
        report(reportRows, "receipt", "تقارير المدفوعات", "فواتير ومدفوعات الشهر");
        divider(reportRows);
        report(reportRows, "star", "أعلى تقارير", "أكثر الأرقام استهلاكًا");
        divider(reportRows);
        report(reportRows, "card", "تفاصيل الدفع", "طرق الدفع والفواتير");
        add(content, reportRows);
        gap(content, 22);
        add(content, center("التقارير التفصيلية مش متاحة في العرض التجريبي.", 12, weak, false));
    }

    private void report(LinearLayout list, String icon, String title, String subtitle) {
        listItem(list, icon, title, subtitle, null, false, true, () -> beginVerification(title));
    }

    private void more(LinearLayout content) {
        add(content, accountCard());
        section(content, "خدمات");
        LinearLayout services = column();
        card(services);
        listItem(services, "swap", "تحويل الرصيد", null, null, false, false, () -> unavailable("تحويل الرصيد"));
        divider(services);
        listItem(services, "mail", "الرسايل الإخبارية", null, null, false, false, () -> unavailable("الرسايل الإخبارية"));
        divider(services);
        listItem(services, "phone", "خدمات المكالمات", null, null, false, false, () -> unavailable("خدمات المكالمات"));
        add(content, services);
        section(content, "الشحن والدفع");
        LinearLayout payment = column();
        card(payment);
        listItem(payment, "receipt", "تفاصيل الدفع", null, null, false, false, () -> beginVerification("تفاصيل الدفع"));
        divider(payment);
        listItem(payment, "card", "ادفع للغير", null, null, false, false, () -> unavailable("ادفع للغير"));
        divider(payment);
        listItem(payment, "wallet", "اشحن للغير", null, null, false, false, () -> unavailable("اشحن للغير"));
        add(content, payment);
    }

    private void settings() {
        LinearLayout content = scroller(stage, 20, 24);
        add(content, header("الإعدادات", true, null));
        gap(content, 18);
        LinearLayout appearance = column();
        card(appearance);
        listItem(appearance, "info", "مظهر التطبيق", "اتبع النظام أو اختر الوضع الفاتح أو الغامق", null, false, false, this::themePicker);
        add(content, appearance);
    }

    private void themePicker() {
        String[] options = {"حسب النظام", "فاتح", "غامق"};
        int selected = getSharedPreferences("display", MODE_PRIVATE).getInt("appearance", 0);
        AlertDialog dialog = new AlertDialog.Builder(this, dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle("مظهر التطبيق")
                .setSingleChoiceItems(options, selected, (window, item) -> {
                    window.dismiss();
                    getSharedPreferences("display", MODE_PRIVATE).edit().putInt("appearance", item).apply();
                    recreate();
                }).setNegativeButton("إلغاء", null).create();
        dialog.show();
        if (dialog.getWindow() != null) dialog.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    }

    private void menu(View anchor) {
        LinearLayout items = column();
        View dim = new View(this);
        dim.setBackgroundColor(0x4D000000);
        stage.addView(dim, new FrameLayout.LayoutParams(MATCH, MATCH));
        dim.setElevation(dp(14));
        items.setBackground(round(card, 24));
        items.setClipToOutline(true);
        pad(items, 0, 7, 0, 7);
        PopupWindow popup = new PopupWindow(items, dp(190), WRAP, true);
        popup.setBackgroundDrawable(round(card, 24));
        popup.setElevation(dp(14));
        popup.setOnDismissListener(() -> stage.removeView(dim));
        menuItem(items, popup, "الإعدادات", () -> show(Screen.SETTINGS));
        menuItem(items, popup, "المساعدة", () -> message("المساعدة", "ادخل برقم موبايلك وكلمة المرور بتاعة حسابك في ڤودافون. التطبيق بيقرأ بياناتك ومش بينفذ أي إجراء على حسابك."));
        menuItem(items, popup, "عن التطبيق", () -> message("My Vodafone", "عرض مستقل وغير رسمي لتصميم One UI بالعربية. التطبيق غير مرتبط بڤودافون ولا يستخدم أي بيانات حساب أو خدمات حقيقية."));
        menuItem(items, popup, "تسجيل الخروج", this::signOut);
        popup.showAsDropDown(anchor, 0, dp(5), Gravity.LEFT);
    }

    private void menuItem(LinearLayout items, PopupWindow menu, String label, Runnable callback) {
        TextView item = text(label, 15, ink, false);
        item.setMinHeight(dp(47));
        pad(item, 18, 5, 18, 5);
        action(item, () -> { menu.dismiss(); callback.run(); });
        add(items, item);
    }

    private void message(String heading, String description) {
        final android.app.Dialog dialog = new android.app.Dialog(this);
        LinearLayout box = column();
        box.setBackground(round(card, 28));
        pad(box, 22, 20, 22, 16);
        add(box, text(heading, 20, ink, true));
        gap(box, 9);
        add(box, text(description, 14, weak, false));
        gap(box, 16);
        add(box, pill("حسنًا", soft, ink, 46, 40, dialog::dismiss));
        dialog.setContentView(box);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setDimAmount(0.40f);
            dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(44), dp(380)), WRAP);
        }
    }

    private void unavailable(String feature) {
        message(feature, "الخدمة دي مش متاحة في التطبيق. التطبيق بيقرأ حسابك بس ومش بينفذ أي إجراء على ڤودافون.");
    }

    private interface MenuClick { void run(View anchor); }

    private LinearLayout header(String label, boolean back, MenuClick action) {
        LinearLayout bar = row();
        bar.setMinimumHeight(dp(back ? 70 : 69));
        if (back) {
            FrameLayout arrow = iconBubble("right", card, ink, 42, 19);
            arrow.setContentDescription("رجوع");
            arrow.setElevation(dp(dark ? 0 : 2));
            action(arrow, this::goBack);
            bar.addView(arrow);
            hgap(bar, 12);
        }
        TextView title = text(label, back ? 20 : 31, ink, true);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        bar.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1));
        if (action != null) {
            FrameLayout more = iconBubble("dots", card, ink, 44, 22);
            more.setContentDescription("الخيارات");
            more.setElevation(dp(dark ? 0 : 3));
            action(more, () -> action.run(more));
            bar.addView(more);
        }
        return bar;
    }

    private void section(LinearLayout column, String label) {
        gap(column, 19);
        TextView title = text(label, 18, ink, true);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        add(column, title);
        gap(column, 12);
    }

    private void tile(LinearLayout services, String title, String glyph) {
        LinearLayout tile = column();
        card(tile);
        tile.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        pad(tile, 5, 13, 5, 10);
        tile.setMinimumHeight(dp(97));
        tile.addView(iconBubble(glyph, accentWash, accentInk, 46, 19));
        gap(tile, 5);
        add(tile, center(title, 13, ink, true));
        action(tile, () -> unavailable(title));
        services.addView(tile, new LinearLayout.LayoutParams(0, WRAP, 1));
    }

    private LinearLayout empty(String title, String description, String glyph) {
        LinearLayout holder = column();
        card(holder);
        pad(holder, 18, 28, 18, 28);
        centeredView(holder, iconBubble(glyph, accentWash, accentInk, 52, 24));
        gap(holder, 10);
        add(holder, center(title, 18, ink, true));
        gap(holder, 5);
        add(holder, center(description, 14, weak, false));
        return holder;
    }

    private void listItem(LinearLayout list, String glyph, String title, String detail, String value,
                          boolean tinted, boolean locked, Runnable callback) {
        LinearLayout entry = row();
        pad(entry, 16, 10, 16, 10);
        entry.setMinimumHeight(dp(detail == null ? 60 : 88));
        entry.addView(iconBubble(glyph, soft, ink, 38, 19));
        hgap(entry, 13);
        LinearLayout texts = column();
        add(texts, text(title, 15, ink, true));
        if (detail != null) {
            gap(texts, 4);
            add(texts, text(detail, 12, weak, false));
        }
        entry.addView(texts, new LinearLayout.LayoutParams(0, WRAP, 1));
        if (locked) {
            hgap(entry, 6);
            entry.addView(tag("كود", accentWash, accentInk));
        }
        if (value != null) {
            hgap(entry, 6);
            entry.addView(text(value, 14, tinted ? accentInk : weak, true));
        }
        if (callback != null) {
            hgap(entry, 11);
            entry.addView(new LineIcon(this, "left", weak), new LinearLayout.LayoutParams(dp(16), dp(16)));
            action(entry, callback);
        }
        add(list, entry);
    }

    private LinearLayout note(String icon, String info) {
        LinearLayout note = row();
        note.setGravity(Gravity.CENTER_VERTICAL);
        note.setBackground(stroke(bg, line, 1, 26));
        pad(note, 17, 12, 17, 12);
        note.addView(new LineIcon(this, icon, weak), new LinearLayout.LayoutParams(dp(18), dp(18)));
        hgap(note, 12);
        note.addView(text(info, 12, weak, false), new LinearLayout.LayoutParams(0, WRAP, 1));
        return note;
    }

    private LinearLayout scroller(FrameLayout parent, int margin, int bottom) {
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        pad(scroll, 0, 0, 0, bottom);
        LinearLayout content = column();
        content.setClipChildren(false);
        content.setClipToPadding(false);
        pad(content, margin, 25, margin, 5);
        scroll.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));
        parent.addView(scroll, new FrameLayout.LayoutParams(MATCH, MATCH));
        pageScroll = scroll;
        return content;
    }

    private FrameLayout iconBubble(String glyph, int background, int foreground, int size, int iconSize) {
        FrameLayout circle = new FrameLayout(this);
        circle.setBackground(round(background, glyph.equals("user") || glyph.equals("dots") || glyph.equals("right") ? size / 2 : Math.round(size * 0.35f)));
        circle.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        circle.addView(new LineIcon(this, glyph, foreground), new FrameLayout.LayoutParams(dp(iconSize), dp(iconSize), Gravity.CENTER));
        return circle;
    }

    private TextView button(String label, boolean primary, Runnable callback) {
        TextView control = pill(label, primary ? accent : soft, primary ? onAccent : ink, 50, 26, callback);
        if (primary) {
            GradientDrawable red = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    dark ? new int[]{0xFFE00016, 0xFFC00012} : new int[]{accent, 0xFFDC000D});
            red.setCornerRadius(dp(26));
            control.setBackground(red);
        }
        if (primary && !dark && Build.VERSION.SDK_INT >= 28) {
            control.setOutlineAmbientShadowColor(accent);
            control.setOutlineSpotShadowColor(accent);
            control.setElevation(dp(4));
        }
        return control;
    }

    private TextView tag(String label, int fill, int foreground) {
        TextView chip = center(label, 12, foreground, true);
        chip.setBackground(round(fill, 12));
        pad(chip, 11, 5, 11, 5);
        chip.setMinimumHeight(dp(35));
        return chip;
    }

    private TextView pill(String label, int fill, int foreground, int height, int radius, Runnable callback) {
        TextView button = center(label, 15, foreground, true);
        button.setMinimumHeight(dp(height));
        button.setBackground(round(fill, radius));
        pad(button, 15, 6, 15, 6);
        action(button, callback);
        return button;
    }

    private TextView link(String label, Runnable callback) {
        TextView out = text(label, 13, accentInk, true);
        out.setMinHeight(dp(46));
        action(out, callback);
        return out;
    }

    private Typeface loadArabicFont(int res) {
        if (Build.VERSION.SDK_INT >= 26) return getResources().getFont(res);
        return Typeface.create("sans-serif", res == R.font.noto_arabic_bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    private TextView text(String label, float size, int shade, boolean strong) {
        TextView v = new TextView(this);
        v.setText(label);
        v.setTextColor(shade);
        v.setTextSize(size);
        v.setTextLocale(Locale.forLanguageTag("ar-EG"));
        v.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        boolean arabic = false;
        for (int i = 0; i < label.length(); i++) {
            char c = label.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) { arabic = true; break; }
        }
        v.setTypeface(arabic ? (strong ? arabicBold : arabicRegular)
                : Typeface.create("sans-serif", strong ? Typeface.BOLD : Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        v.setLineSpacing(dp(1), 1f);
        return v;
    }

    private TextView center(String label, float size, int shade, boolean strong) {
        TextView v = text(label, size, shade, strong);
        v.setGravity(Gravity.CENTER);
        v.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        return v;
    }

    private LinearLayout column() {
        LinearLayout out = new LinearLayout(this);
        out.setOrientation(LinearLayout.VERTICAL);
        out.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return out;
    }

    private LinearLayout row() {
        LinearLayout out = new LinearLayout(this);
        out.setOrientation(LinearLayout.HORIZONTAL);
        out.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        out.setGravity(Gravity.CENTER_VERTICAL);
        out.setBaselineAligned(false);
        return out;
    }

    private void centeredView(LinearLayout column, View item) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) item.getLayoutParams();
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        column.addView(item, lp);
    }

    private void card(View view) {
        view.setBackground(round(card, 26));
        view.setElevation(dp(dark ? 0 : 2));
        if (!dark && Build.VERSION.SDK_INT >= 28) {
            view.setOutlineAmbientShadowColor(0x66000000);
            view.setOutlineSpotShadowColor(0x66000000);
        }
        view.setClipToOutline(true);
    }

    private void action(View view, Runnable click) {
        view.setFocusable(true);
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x22FFFFFF : 0x18000000), null, round(Color.WHITE, 18)));
        view.setOnClickListener(u -> click.run());
        if (view instanceof TextView) {
            view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(android.widget.Button.class.getName());
                }
            });
        }
    }

    private void pad(View view, int start, int top, int end, int bottom) { view.setPaddingRelative(dp(start), dp(top), dp(end), dp(bottom)); }
    private int color(int res) { return getColor(res); }
    private int dp(float value) { return Math.round(getResources().getDisplayMetrics().density * value); }
    private void add(LinearLayout list, View item) { list.addView(item, new LinearLayout.LayoutParams(MATCH, WRAP)); }
    private void gap(LinearLayout list, int size) { list.addView(new View(this), new LinearLayout.LayoutParams(1, dp(size))); }
    private void hgap(LinearLayout list, int size) { list.addView(new View(this), new LinearLayout.LayoutParams(dp(size), 1)); }
    private void stretch(LinearLayout list) { list.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1)); }
    private void divider(LinearLayout list) {
        View v = new View(this);
        v.setBackgroundColor(line);
        list.addView(v, new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(0.5f))));
    }
    private GradientDrawable round(int fill, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radius));
        return d;
    }
    private GradientDrawable stroke(int fill, int border, int width, int radius) {
        GradientDrawable d = round(fill, radius);
        d.setStroke(dp(width), border);
        return d;
    }
}
