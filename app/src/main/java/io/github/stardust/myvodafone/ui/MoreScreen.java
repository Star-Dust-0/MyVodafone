package io.github.stardust.myvodafone.ui;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.stardust.myvodafone.LineIcon;
import io.github.stardust.myvodafone.domain.model.AccountSnapshot;

/** The more tab: account management, the app's own settings, and signing out. */
public final class MoreScreen {
    public interface Host {
        AccountSnapshot account();

        void onRefresh();

        void onOpenSite();

        void onNearestStore();

        void onAppearance();

        void onPrivacy();

        void onAbout();

        void onSignOut();

        /** The version this build reports, shown next to the about entry. */
        String version();
    }

    private final Activity activity;
    private final UiKit kit;
    private final Host host;

    public MoreScreen(Activity activity, UiKit kit, Host host) {
        this.activity = activity;
        this.kit = kit;
        this.host = host;
    }

    public void build(LinearLayout content) {
        AccountSnapshot shown = host.account();
        LinearLayout accountCard = kit.row();
        kit.card(accountCard);
        kit.pad(accountCard, 16, 13, 16, 13);
        accountCard.setMinimumHeight(kit.dp(91));
        accountCard.addView(kit.iconBubble("user", kit.soft, kit.weak, 46, 24));
        kit.hgap(accountCard, 12);
        LinearLayout names = kit.column();
        kit.add(names, kit.text(shown.getName() == null || shown.getName().isEmpty() ? "حسابي" : shown.getName(),
                16, kit.ink, true));
        kit.gap(names, 4);
        TextView number = kit.text(shown.getPhone(), 13, kit.weak, false);
        number.setTextDirection(View.TEXT_DIRECTION_LTR);
        kit.add(names, number);
        accountCard.addView(names, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        kit.hgap(accountCard, 6);
        accountCard.addView(kit.tag(shown.getPlanName(), kit.accentWash, kit.accentInk));
        kit.add(content, accountCard);

        kit.section(content, "إدارة الحساب");
        LinearLayout accountRows = kit.column();
        kit.card(accountRows);
        kit.listItem(accountRows, "refresh", "تحديث البيانات الآن", null, null, false, false, host::onRefresh);
        kit.divider(accountRows);
        kit.listItem(accountRows, "external", "فتح حسابي على موقع ڤودافون", null, null, false, false, host::onOpenSite);
        kit.divider(accountRows);
        kit.listItem(accountRows, "store", "أقرب فرع ڤودافون", null, null, false, false, host::onNearestStore);
        kit.add(content, accountRows);

        kit.section(content, "التطبيق");
        LinearLayout appRows = kit.column();
        kit.card(appRows);
        kit.listItem(appRows, "info", "مظهر التطبيق", "حسب النظام أو فاتح أو غامق", null, false, false, host::onAppearance);
        kit.divider(appRows);
        kit.listItem(appRows, "shield", "المساعدة والخصوصية", null, null, false, false, host::onPrivacy);
        kit.divider(appRows);
        kit.listItem(appRows, "star", "عن التطبيق والإصدار", null, host.version(), false, false, host::onAbout);
        kit.divider(appRows);
        dangerItem(appRows, "تسجيل الخروج", host::onSignOut);
        kit.add(content, appRows);
    }

    private void dangerItem(LinearLayout list, String label, Runnable callback) {
        LinearLayout entry = kit.row();
        kit.pad(entry, 16, 10, 16, 10);
        entry.setMinimumHeight(kit.dp(60));
        entry.addView(new LineIcon(activity, "right", kit.accent), new LinearLayout.LayoutParams(kit.dp(18), kit.dp(18)));
        kit.hgap(entry, 13);
        kit.addInline(entry, kit.text(label, 15, kit.accent, true));
        kit.stretch(entry);
        kit.action(entry, callback);
        kit.add(list, entry);
    }
}
