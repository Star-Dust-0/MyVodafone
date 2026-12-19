package io.github.stardust.myvodafone.ui;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.stardust.myvodafone.data.Account;
import io.github.stardust.myvodafone.data.UsageBucket;

/** The plan tab: every allowance the account reports, each with its own figures. */
public final class PlanScreen {
    public interface Host {
        Account account();

        void onManagePlan();
    }

    private final Activity activity;
    private final UiKit kit;
    private final Host host;

    public PlanScreen(Activity activity, UiKit kit, Host host) {
        this.activity = activity;
        this.kit = kit;
        this.host = host;
    }

    public void build(LinearLayout content) {
        Account shown = host.account();
        if (shown.buckets.isEmpty()) {
            kit.add(content, kit.empty("لا توجد باقة نشطة حالياً",
                    "الحساب ده عليه رصيد بس، ومفيش باقة مسجّلة عليه.", "mobile"));
        } else {
            for (UsageBucket bucket : shown.buckets) {
                kit.add(content, bucketCard(bucket));
                kit.gap(content, 12);
            }
        }
        kit.gap(content, 6);
        LinearLayout rows = kit.column();
        kit.card(rows);
        kit.listItem(rows, "mobile", "نظام الحساب", null, shown.planName, false, false, null);
        if (!shown.balance.isEmpty()) {
            kit.divider(rows);
            // Ink, not the accent: a normal balance is a figure, not a warning.
            kit.listItem(rows, "wallet", "الرصيد", null,
                    shown.balance + " " + (shown.currency.isEmpty() ? "جنيه" : shown.currency), false, false, null);
        }
        kit.add(content, rows);
        kit.gap(content, 15);
        kit.add(content, kit.externalButton("إدارة الباقة على موقع ڤودافون", host::onManagePlan));
    }

    /** What the figure means, in words, without claiming a fraction the account does not have. */
    static String figureCaption(UsageBucket bucket) {
        if (bucket.negative()) return "الاستهلاك أكتر من المتاح";
        if (bucket.total <= 0) return "مفيش رصيد مسجّل للوحدة دي";
        return "من " + bucket.totalText();
    }

    private LinearLayout bucketCard(UsageBucket bucket) {
        LinearLayout box = kit.column();
        kit.card(box);
        kit.pad(box, 18, 16, 18, 18);
        // The title takes the width it needs and the unit tag never squeezes it, whatever the name is.
        LinearLayout header = kit.row();
        TextView title = kit.text(bucket.titleAr, 15, kit.ink, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(title, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        kit.hgap(header, 8);
        TextView unit = kit.tag(bucket.unitLabel, kit.soft, kit.weak);
        unit.setMaxLines(1);
        unit.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(unit, new LinearLayout.LayoutParams(UiKit.WRAP, UiKit.WRAP));
        kit.add(box, header);
        kit.gap(box, 10);
        // The figure and its caption each get a full line, so a long name can never squeeze the caption.
        TextView main = kit.text(bucket.remainingText(), 34, kit.ink, true);
        main.setMaxLines(1);
        main.setEllipsize(android.text.TextUtils.TruncateAt.END);
        kit.add(box, main);
        kit.gap(box, 2);
        kit.add(box, kit.text(figureCaption(bucket), 13, kit.weak, true));
        kit.gap(box, 14);
        FrameLayout progress = new FrameLayout(activity);
        progress.setContentDescription(bucket.remainingText() + " من " + bucket.totalText());
        progress.setBackground(kit.round(kit.soft, 7));
        View fill = new View(activity);
        fill.setBackground(kit.round(kit.accent, 7));
        progress.addView(fill, new FrameLayout.LayoutParams(0, UiKit.MATCH, Gravity.START));
        progress.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int width = Math.round((r - l) * bucket.progress());
            android.view.ViewGroup.LayoutParams p = fill.getLayoutParams();
            if (p.width != width) {
                p.width = width;
                fill.setLayoutParams(p);
            }
        });
        progress.setVisibility(bucket.hasTotal() ? View.VISIBLE : View.GONE);
        box.addView(progress, new LinearLayout.LayoutParams(UiKit.MATCH, kit.dp(8)));
        if (!bucket.renewalDate.isEmpty()) {
            kit.gap(box, 14);
            LinearLayout date = kit.row();
            date.addView(kit.text("التجديد بعد " + bucket.daysToRenewal + " يوم", 12, kit.weak, false),
                    new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
            date.addView(kit.text(bucket.renewalDate, 12, kit.ink, true));
            kit.add(box, date);
        }
        return box;
    }
}
