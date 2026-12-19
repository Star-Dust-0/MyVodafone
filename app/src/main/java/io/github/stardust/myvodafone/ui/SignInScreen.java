package io.github.stardust.myvodafone.ui;

import android.app.Activity;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.stardust.myvodafone.BuildConfig;
import io.github.stardust.myvodafone.R;
import io.github.stardust.myvodafone.ToggleSwitch;

/** The sign-in screen: the number and password the person types, and the two official-site links. */
public final class SignInScreen {
    public interface Host {
        boolean busy();

        String phone();

        String password();

        boolean remember();

        /** The message to show under the fields, or null when the last attempt did not fail. */
        String failureMessage();

        boolean hasDiagnostics();

        void onPhoneChanged(String value);

        void onPasswordChanged(String value);

        void onRememberChanged(boolean value);

        void onSubmit();

        void onBrowserSignIn();

        void onForgotPassword();

        void onSignUp();

        void onShowDiagnostics();
    }

    private final Activity activity;
    private final UiKit kit;
    private final Host host;
    private boolean reveal;
    private EditText phoneInput, passwordInput;

    public SignInScreen(Activity activity, UiKit kit, Host host) {
        this.activity = activity;
        this.kit = kit;
        this.host = host;
    }

    public void build(LinearLayout content) {
        int signTop = Math.min(104, Math.max(40, activity.getResources().getConfiguration().screenHeightDp / 8));
        kit.gap(content, signTop);
        LinearLayout brand = kit.row();
        kit.pad(brand, 0, 0, 0, 0);
        FrameLayout mark = new FrameLayout(activity);
        mark.setLayoutParams(new LinearLayout.LayoutParams(kit.dp(54), kit.dp(54)));
        mark.setBackground(kit.round(kit.accent, 28));
        android.widget.ImageView logo = new android.widget.ImageView(activity);
        logo.setImageResource(R.drawable.ic_signin_mark);
        logo.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        mark.addView(logo, new FrameLayout.LayoutParams(kit.dp(31), kit.dp(31), Gravity.CENTER));
        mark.setClipToOutline(true);
        brand.addView(mark);
        kit.hgap(brand, 12);
        LinearLayout wordmark = kit.column();
        kit.add(wordmark, kit.text("My Vodafone", 18, kit.ink, true));
        kit.gap(wordmark, 2);
        kit.add(wordmark, kit.text("حسابك في ڤودافون مصر", 12, kit.weak, false));
        brand.addView(wordmark, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        kit.add(content, brand);
        kit.gap(content, 43);
        kit.add(content, kit.text("تسجيل الدخول", 31, kit.ink, true));
        kit.gap(content, 5);
        kit.add(content, kit.text("ادخل برقم موبايلك وكلمة المرور بتاعة حسابك.", 14, kit.weak, false));
        kit.gap(content, 36);
        kit.add(content, inputField("رقم الموبايل", host.phone(), false));
        kit.gap(content, 15);
        kit.add(content, inputField("كلمة المرور", host.password(), true));
        kit.gap(content, 10);
        LinearLayout options = kit.row();
        ToggleSwitch toggle = new ToggleSwitch(activity, kit.accent, kit.soft, host.remember());
        toggle.setContentDescription("تذكرني");
        toggle.onChange = state -> host.onRememberChanged(state);
        options.addView(toggle, new LinearLayout.LayoutParams(kit.dp(53), kit.dp(48)));
        kit.hgap(options, 2);
        TextView rememberLabel = kit.text("تذكرني", 14, kit.ink, true);
        rememberLabel.setOnClickListener(v -> toggle.toggle());
        options.addView(rememberLabel);
        kit.stretch(options);
        options.addView(kit.link("نسيت كلمة المرور؟", host::onForgotPassword));
        kit.add(content, options);
        String failure = host.failureMessage();
        if (failure != null) {
            kit.gap(content, 12);
            TextView note = errorNote(failure);
            kit.add(content, note);
            if (host.hasDiagnostics()) {
                if (BuildConfig.DEBUG) {
                    kit.gap(content, 4);
                    TextView details = kit.link("تفاصيل المحاولة", host::onShowDiagnostics);
                    details.setTextSize(12);
                    kit.add(content, details);
                } else {
                    // Release: nothing on screen points at it; a long press on the message opens it.
                    note.setOnLongClickListener(v -> {
                        host.onShowDiagnostics();
                        return true;
                    });
                }
            }
        }
        kit.gap(content, 14);
        TextView submit = kit.button(host.busy() ? "بيدخل…" : "دخول", true, host::onSubmit);
        if (host.busy()) submit.setEnabled(false);
        kit.add(content, submit);
        kit.gap(content, 10);
        TextView browserSignIn = kit.center("الدخول عبر متصفح التطبيق", 14, kit.accentInk, true);
        kit.action(browserSignIn, host::onBrowserSignIn);
        browserSignIn.setMinHeight(kit.dp(42));
        kit.add(content, browserSignIn);
        kit.gap(content, 13);
        TextView signup = kit.center("معندكش حساب؟ تسجيل حساب جديد", 14, kit.accentInk, true);
        kit.action(signup, host::onSignUp);
        signup.setMinHeight(kit.dp(42));
        kit.add(content, signup);
        kit.gap(content, 64);
        kit.add(content, kit.note("shield", "تطبيق غير رسمي. بيانات الدخول بتروح لڤودافون بس، والتطبيق بيقرأ حسابك ومش بيعدل فيه."));
    }

    private LinearLayout inputField(String title, String value, boolean secret) {
        LinearLayout field = kit.column();
        TextView label = kit.text(title, 13, kit.weak, true);
        kit.pad(label, 4, 0, 4, 6);
        kit.add(field, label);
        LinearLayout box = kit.row();
        box.setBackground(kit.round(kit.soft, 18));
        box.setMinimumHeight(kit.dp(56));
        kit.pad(box, 16, 7, 16, 7);
        EditText input = new EditText(activity);
        input.setText(value == null ? "" : value);
        input.setTextSize(15);
        input.setTextColor(kit.ink);
        input.setHintTextColor(kit.weak);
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
        input.setTypeface(kit.text("", 13, kit.ink, false).getTypeface());
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override public void afterTextChanged(Editable s) {
                if (secret) host.onPasswordChanged(s.toString());
                else host.onPhoneChanged(s.toString());
            }
        });
        box.addView(input, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        if (secret) {
            FrameLayout control = kit.iconBubble("eye", android.graphics.Color.TRANSPARENT, kit.weak, 36, 13);
            control.setContentDescription("إظهار أو إخفاء كلمة المرور");
            kit.action(control, () -> {
                reveal = !reveal;
                input.setInputType(InputType.TYPE_CLASS_TEXT | (reveal
                        ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                input.setSelection(input.getText().length());
            });
            box.addView(control);
        }
        kit.add(field, box);
        return field;
    }

    private TextView errorNote(String message) {
        TextView view = kit.text(message, 13, kit.accentInk, false);
        view.setBackground(kit.round(kit.accentWash, 14));
        kit.pad(view, 14, 12, 14, 12);
        return view;
    }

    /** Puts the cursor back in the number field, for a screen rebuilt after a failed attempt. */
    public void focusPhone() {
        if (phoneInput != null) phoneInput.requestFocus();
    }
}
