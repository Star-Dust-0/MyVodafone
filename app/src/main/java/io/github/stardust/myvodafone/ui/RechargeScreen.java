package io.github.stardust.myvodafone.ui;

import android.app.Activity;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.stardust.myvodafone.data.Account;

/**
 * The recharge screen: the amount, the way he wants to pay, and a review step that shows what the
 * charge is before anything happens.
 *
 * <p>The app sends no recharge itself. The review step shows the amount and says plainly that the
 * fee and the total are the ones the operator's own secure page shows before it takes anything, and
 * the button that leaves the app says so. Nothing is charged from a tap here.
 */
public final class RechargeScreen {
    public interface Host {
        Account account();

        /** The operator's own recharge page, for the payment itself. */
        void onOpenSitePage(String path, String title);

        void onLeaveRecharge();
    }

    private static final int[] QUICK = {20, 50, 100, 200};

    private final Activity activity;
    private final UiKit kit;
    private final Host host;

    private LinearLayout content;
    private EditText amountInput;
    private String amount = "";
    private String method = "card";
    private boolean reviewing;
    private String error = "";

    public RechargeScreen(Activity activity, UiKit kit, Host host) {
        this.activity = activity;
        this.kit = kit;
        this.host = host;
    }

    public void build(LinearLayout content) {
        this.content = content;
        render();
    }

    /** True once the review step is showing, so the host knows Back returns to the form first. */
    public boolean reviewing() {
        return reviewing;
    }

    /** Leaves the review step for the form; false when the form is already showing. */
    public boolean stepBack() {
        if (!reviewing) return false;
        reviewing = false;
        render();
        return true;
    }

    private void render() {
        content.removeAllViews();
        kit.add(content, kit.header("شحن الرصيد", true, null, host::onLeaveRecharge));
        kit.gap(content, 4);
        if (reviewing) review(); else form();
    }

    private void form() {
        Account shown = host.account();
        LinearLayout balance = kit.row();
        kit.card(balance);
        kit.listItem(balance, "wallet", "الرصيد الحالي", null,
                shown.balance.isEmpty() ? "—" : shown.balance + " " + (shown.currency.isEmpty() ? "جنيه" : shown.currency),
                false, false, null);
        kit.add(content, balance);

        kit.section(content, "المبلغ");
        LinearLayout amountCard = kit.column();
        kit.card(amountCard);
        LinearLayout entry = kit.row();
        kit.pad(entry, 16, 14, 16, 14);
        amountInput = new EditText(activity);
        amountInput.setText(amount);
        amountInput.setTextSize(24);
        amountInput.setTextColor(kit.ink);
        amountInput.setHintTextColor(kit.weak);
        amountInput.setHint("0");
        amountInput.setBackground(null);
        amountInput.setPadding(0, 0, 0, 0);
        amountInput.setSingleLine(true);
        amountInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        amountInput.setGravity(android.view.Gravity.CENTER_VERTICAL);
        amountInput.setContentDescription("المبلغ بالجنيه");
        amountInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }

            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }

            @Override public void afterTextChanged(android.text.Editable s) {
                amount = s.toString();
                error = "";
            }
        });
        entry.addView(amountInput, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        kit.hgap(entry, 8);
        entry.addView(kit.text("جنيه", 15, kit.weak, true));
        kit.add(amountCard, entry);
        kit.divider(amountCard);
        LinearLayout chips = kit.row();
        kit.pad(chips, 12, 10, 12, 10);
        for (int value : QUICK) {
            TextView chip = kit.pill(String.valueOf(value), kit.soft, kit.ink, 38, 19, () -> {
                amount = String.valueOf(value);
                if (amountInput != null) {
                    amountInput.setText(amount);
                    amountInput.setSelection(amount.length());
                }
            });
            chips.addView(chip, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
            if (value != QUICK[QUICK.length - 1]) kit.hgap(chips, 8);
        }
        kit.add(amountCard, chips);
        kit.add(content, amountCard);
        if (!error.isEmpty()) {
            kit.gap(content, 8);
            kit.add(content, kit.text(error, 13, kit.accentInk, true));
        }

        kit.section(content, "طريقة الشحن");
        LinearLayout methods = kit.column();
        kit.card(methods);
        methodRow(methods, "card", "بطاقة ائتمان أو خصم", "card");
        kit.divider(methods);
        methodRow(methods, "receipt", "كارت شحن", "voucher");
        kit.add(content, methods);

        kit.gap(content, 14);
        kit.add(content, kit.note("shield",
                "مفيش أي مبلغ بيتخصم من هنا. المراجعة بتوريك المبلغ، والرسوم والإجمالي هما اللي صفحة "
                        + "ڤودافون بتعرضهم قبل الدفع."));
        kit.gap(content, 16);
        kit.add(content, kit.button("مراجعة الشحن", true, this::toReview));

        kit.section(content, "آخر الشحنات");
        LinearLayout last = kit.column();
        kit.card(last);
        kit.listItem(last, "receipt", "آخر شحناتك", "بتظهر على حسابك على موقع ڤودافون", "على الموقع",
                false, false, () -> host.onOpenSitePage("/spa/recharge", "شحن الرصيد"));
        kit.add(content, last);
    }

    private void methodRow(LinearLayout list, String glyph, String title, String key) {
        LinearLayout row = kit.row();
        kit.pad(row, 16, 12, 16, 12);
        row.setMinimumHeight(kit.dp(60));
        row.addView(kit.iconBubble(glyph, kit.soft, kit.ink, 38, 19));
        kit.hgap(row, 13);
        row.addView(kit.text(title, 15, kit.ink, true), new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        boolean selected = key.equals(method);
        if (selected) row.addView(kit.tag("مختار", kit.accentWash, kit.accentInk));
        kit.action(row, () -> {
            method = key;
            render();
        });
        kit.add(list, row);
    }

    private void toReview() {
        String typed = amount == null ? "" : amount.trim();
        if (typed.isEmpty() || !typed.matches("\\d{1,6}") || Integer.parseInt(typed) <= 0) {
            error = "اكتب مبلغ صحيح بالجنيه، أكبر من صفر.";
            render();
            return;
        }
        amount = typed;
        reviewing = true;
        render();
    }

    private void review() {
        Account shown = host.account();
        kit.add(content, kit.text("راجع قبل ما تكمّل", 16, kit.ink, true));
        kit.gap(content, 12);
        LinearLayout summary = kit.column();
        kit.card(summary);
        kit.listItem(summary, "phone", "الرقم", null, shown.phone, false, false, null);
        kit.divider(summary);
        kit.listItem(summary, "wallet", "المبلغ", null, amount + " جنيه", false, false, null);
        kit.divider(summary);
        kit.listItem(summary, "receipt", "الرسوم", "بتتحدد على صفحة ڤودافون قبل الدفع", "على الصفحة",
                false, false, null);
        kit.divider(summary);
        kit.listItem(summary, "card", "طريقة الشحن", null,
                "card".equals(method) ? "بطاقة ائتمان أو خصم" : "كارت شحن", false, false, null);
        kit.add(content, summary);
        kit.gap(content, 14);
        kit.add(content, kit.note("shield",
                "الإجمالي هو المبلغ زايد الرسوم اللي صفحة ڤودافون هتوريك قبل الدفع. التطبيق مش بيخصم "
                        + "حاجة بنفسه، ومش بيبعت شحن من غير ما تدفع هناك."));
        kit.gap(content, 16);
        kit.add(content, kit.externalButton("كمّل على موقع ڤودافون",
                () -> host.onOpenSitePage("/spa/recharge", "شحن الرصيد")));
        kit.gap(content, 10);
        kit.add(content, kit.button("رجوع", false, () -> {
            reviewing = false;
            render();
        }));
        kit.gap(content, 18);
    }
}
