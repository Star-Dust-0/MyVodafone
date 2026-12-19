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
            kit.listItem(rows, "wallet", "الرصيد", null,
                    shown.balance + " " + (shown.currency.isEmpty() ? "جنيه" : shown.currency), true, false, null);
        }
        kit.add(content, rows);
        kit.gap(content, 15);
        kit.add(content, kit.externalButton("إدارة الباقة على موقع ڤودافون", host::onManagePlan));
    }

    private LinearLayout bucketCard(UsageBucket bucket) {
        LinearLayout box = kit.column();
        kit.card(box);
        kit.pad(box, 18, 16, 18, 18);
        LinearLayout header = kit.row();
        header.addView(kit.text(bucket.titleAr, 15, kit.ink, true));
        kit.stretch(header);
        header.addView(kit.tag(bucket.unitLabel, kit.soft, kit.weak));
        kit.add(box, header);
        kit.gap(box, 10);
        LinearLayout number = kit.row();
        number.setGravity(Gravity.BOTTOM);
        TextView main = kit.text(bucket.remainingText(), 40, kit.ink, true);
        main.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        number.addView(main, new LinearLayout.LayoutParams(UiKit.WRAP, UiKit.WRAP));
        kit.hgap(number, 8);
        TextView caption = kit.text("من " + bucket.totalText() + " " + bucket.unitLabel, 14, kit.weak, true);
        kit.pad(caption, 0, 0, 0, 7);
        number.addView(caption, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        kit.add(box, number);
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
