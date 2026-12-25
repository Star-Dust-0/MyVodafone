package io.github.stardust.myvodafone.ui;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.stardust.myvodafone.LineIcon;
import io.github.stardust.myvodafone.domain.model.AccountSnapshot;
import io.github.stardust.myvodafone.domain.model.QuotaBucket;

/** The home tab: the account, the allowance it leads with, the balance, and three real services. */
public final class HomeScreen {
    public interface Host {
        AccountSnapshot account();

        /** How old the reading on screen is, in words. */
        String readingAge();

        void onRefresh();

        void onNearestStore();

        void onOpenSite();

        void onCharge();

        void onManagePlan();

        void onAccountDetails();
    }

    private final Activity activity;
    private final UiKit kit;
    private final Host host;

    public HomeScreen(Activity activity, UiKit kit, Host host) {
        this.activity = activity;
        this.kit = kit;
        this.host = host;
    }

    public void build(LinearLayout content) {
        AccountSnapshot shown = host.account();
        kit.add(content, accountCard(shown));
        kit.gap(content, 6);
        TextView updated = kit.text("آخر تحديث: " + host.readingAge(), 11, kit.weak, false);
        kit.pad(updated, 4, 0, 4, 0);
        kit.add(content, updated);
        kit.gap(content, 12);
        kit.add(content, usageCard(shown));
        kit.gap(content, 12);
        kit.add(content, moneyCard(shown));
        kit.section(content, "أهم الخدمات");
        LinearLayout services = kit.row();
        services.setGravity(Gravity.TOP);
        tile(services, "تحديث البيانات", "refresh", host::onRefresh);
        kit.hgap(services, 9);
        tile(services, "محدد الفروع", "store", host::onNearestStore);
        kit.hgap(services, 9);
        tile(services, "موقع ڤودافون", "external", host::onOpenSite);
        kit.add(content, services);
    }

    private LinearLayout accountCard(AccountSnapshot shown) {
        LinearLayout box = kit.row();
        kit.card(box);
        kit.pad(box, 16, 13, 16, 13);
        box.setMinimumHeight(kit.dp(91));
        box.addView(kit.iconBubble("user", kit.soft, kit.weak, 46, 24));
        kit.hgap(box, 12);
        LinearLayout names = kit.column();
        kit.add(names, kit.text(shown.getName() == null || shown.getName().isEmpty() ? "حسابي" : shown.getName(), 16, kit.ink, true));
        kit.gap(names, 4);
        TextView number = kit.text(shown.getPhone(), 13, kit.weak, false);
        number.setTextDirection(View.TEXT_DIRECTION_LTR);
        kit.add(names, number);
        box.addView(names, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        kit.hgap(box, 6);
        box.addView(kit.tag(shown.getPlanName(), kit.accentWash, kit.accentInk));
        kit.hgap(box, 10);
        box.addView(new LineIcon(activity, "left", kit.weak), new LinearLayout.LayoutParams(kit.dp(16), kit.dp(16)));
        kit.action(box, host::onAccountDetails);
        return box;
    }

    private LinearLayout usageCard(AccountSnapshot shown) {
        LinearLayout box = kit.column();
        kit.card(box);
        kit.pad(box, 18, 17, 18, 18);
        LinearLayout header = kit.row();
        header.addView(kit.text("الباقة الحالية", 13, kit.weak, true));
        kit.stretch(header);
        header.addView(kit.tag(shown.getPlanName(), kit.accentWash, kit.accentInk));
        kit.add(box, header);
        QuotaBucket primary = shown.primaryBucket();
        if (primary == null) {
            kit.gap(box, 12);
            kit.add(box, kit.text("لا توجد باقة نشطة حالياً", 19, kit.ink, true));
            kit.gap(box, 6);
            kit.add(box, kit.text("الحساب ده عليه رصيد بس، ومفيش باقة مسجّلة على الموقع.", 13, kit.weak, false));
        } else {
            kit.gap(box, 10);
            TextView figure = kit.text(primary.remainingText(), 34, kit.ink, true);
            figure.setMaxLines(1);
            figure.setEllipsize(android.text.TextUtils.TruncateAt.END);
            kit.add(box, figure);
            kit.gap(box, 2);
            kit.add(box, kit.text(PlanScreen.figureCaption(primary), 13, kit.weak, true));
            kit.gap(box, 15);
            if (primary.hasTotal()) {
                // Explicit bounds: added with wrap-content the meter measured itself to nothing and
                // drew an empty track while the figures beside it were right.
                box.addView(progress(primary), new LinearLayout.LayoutParams(UiKit.MATCH, kit.dp(8)));
                kit.gap(box, 15);
            }
            if (primary.getRenewalDate().isEmpty()) {
                // No date from the site means no countdown: "0 days" would read as an expired package.
                kit.add(box, kit.text("تاريخ التجديد مش ظاهر على حسابك", 12, kit.weak, false));
            } else {
                LinearLayout date = kit.row();
                date.addView(kit.text(primary.getDaysToRenewal() + " يوم على التجديد", 12, kit.weak, false),
                        new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
                date.addView(kit.text(primary.getRenewalDate(), 12, kit.ink, true));
                kit.add(box, date);
            }
        }
        kit.gap(box, 23);
        LinearLayout bar = kit.row();
        bar.addView(kit.button("إدارة الباقة", true, host::onManagePlan),
                new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        kit.add(box, bar);
        return box;
    }

    private LinearLayout moneyCard(AccountSnapshot shown) {
        LinearLayout money = kit.row();
        kit.card(money);
        kit.pad(money, 18, 15, 18, 15);
        money.setMinimumHeight(kit.dp(112));
        LinearLayout values = kit.column();
        kit.add(values, kit.text("رصيدي", 14, kit.weak, true));
        kit.gap(values, 7);
        LinearLayout balance = kit.row();
        balance.setBaselineAligned(false);
        balance.addView(kit.text(shown.getBalance().isEmpty() ? "—" : shown.getBalance(), 27, kit.ink, true));
        kit.hgap(balance, 6);
        balance.addView(kit.text(shown.getCurrency().isEmpty() ? "جنيه" : shown.getCurrency(), 13, kit.weak, true));
        kit.add(values, balance);
        money.addView(values, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        money.addView(kit.externalPill("شحن", kit.accentWash, kit.accentInk, 37, 68, host::onCharge));
        return money;
    }

    private MeterView progress(QuotaBucket bucket) {
        MeterView bar = new MeterView(activity, kit.soft, kit.accent, kit.dp(7));
        bar.setContentDescription(bucket.remainingText() + " من " + bucket.totalText());
        bar.setFraction(bucket.progress());
        bar.setMinimumHeight(kit.dp(8));
        return bar;
    }

    private void tile(LinearLayout services, String title, String glyph, Runnable callback) {
        LinearLayout tile = kit.column();
        kit.card(tile);
        tile.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        kit.pad(tile, 5, 13, 5, 10);
        tile.setMinimumHeight(kit.dp(97));
        tile.addView(kit.iconBubble(glyph, kit.accentWash, kit.accentInk, 46, 19));
        kit.gap(tile, 5);
        kit.add(tile, kit.center(title, 13, kit.ink, true));
        tile.setContentDescription(title);
        kit.action(tile, callback);
        services.addView(tile, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
    }
}
