package io.github.stardust.myvodafone.ui;

import android.app.Activity;
import android.widget.LinearLayout;

import io.github.stardust.myvodafone.data.parser.ServiceGrouper;
import io.github.stardust.myvodafone.domain.model.AccountSnapshot;
import io.github.stardust.myvodafone.domain.model.ConsumptionCounter;
import io.github.stardust.myvodafone.domain.model.QuotaBucket;
import io.github.stardust.myvodafone.domain.model.ServiceGroup;

/**
 * The services tab: the line's own services with their allowances, the products the site lists that
 * this line does not carry, and the few options that still belong to the site.
 *
 * <p>Nothing on this screen is invented. A service appears because the live report carried it; a
 * product is listed as not carried because the site itself answers that it is not on this line; and
 * an option that needs the site says so before it is tapped.
 */
public final class ServicesScreen {
    public interface Host {
        AccountSnapshot account();

        /** Opens one page of the operator's own site, for the options the app does not run itself. */
        void onOpenSitePage(String path, String title);

    }

    private final Activity activity;
    private final UiKit kit;
    private final Host host;

    public ServicesScreen(Activity activity, UiKit kit, Host host) {
        this.activity = activity;
        this.kit = kit;
        this.host = host;
    }

    public void build(LinearLayout content) {
        AccountSnapshot shown = host.account();
        kit.section(content, "خدمات خطك");
        if (shown.getQuotaBuckets().isEmpty() && shown.getCounters().isEmpty()) {
            kit.add(content, kit.empty("مفيش خدمات مسجّلة على الخط ده",
                    "الموقع مردّش بأي باقة أو رصيد للخط ده لحد دلوقتي.", "bars"));
        } else {
            for (ServiceGroup group : ServiceGrouper.groups(shown)) {
                kit.add(content, groupCard(group));
                kit.gap(content, 12);
            }
        }
        if (!shown.getBalance().isEmpty()) {
            LinearLayout money = kit.column();
            kit.card(money);
            // Ink, not the accent: a normal balance is a figure, not a warning.
            kit.listItem(money, "wallet", "رصيد الشحن", null,
                    shown.getBalance() + " " + (shown.getCurrency().isEmpty() ? "جنيه" : shown.getCurrency()), false, false, null);
            kit.add(content, money);
        }

        kit.section(content, "على موقع ڤودافون");
        LinearLayout portal = kit.column();
        kit.card(portal);
        kit.listItem(portal, "card", "شحن الرصيد", "ببطاقة أو بكارت شحن، جوه التطبيق", null,
                false, false, () -> host.onOpenSitePage("/spa/recharge", "شحن الرصيد"));
        kit.divider(portal);
        kit.listItem(portal, "swap", "تحويل الرصيد", "لحد 50 جنيه في المرة، بتكلفة 2% بحد أدني 0.20 جنيه", null,
                false, false, () -> host.onOpenSitePage("/spa/balanceTransfer", "تحويل الرصيد"));
        kit.divider(portal);
        kit.listItem(portal, "store", "محدد الفروع", null, "على الموقع", false, false,
                () -> host.onOpenSitePage("/spa/storeLocator", "محدد الفروع"));
        kit.divider(portal);
        kit.listItem(portal, "group", "مشاركة العائلة", null, "على الموقع", false, false,
                () -> host.onOpenSitePage("/spa/familySharing", "مشاركة العائلة"));
        kit.add(content, portal);
    }

    /** One service, with every allowance the report carried under it. */
    private LinearLayout groupCard(ServiceGroup group) {
        LinearLayout box = kit.column();
        kit.card(box);
        LinearLayout head = kit.row();
        kit.pad(head, 16, 13, 16, 10);
        head.addView(kit.iconBubble(group.getGlyph(), kit.soft, kit.ink, 38, 19));
        kit.hgap(head, 13);
        head.addView(kit.text(group.getTitle(), 15, kit.ink, true), new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
        kit.add(box, head);
        for (QuotaBucket bucket : group.getBuckets()) {
            kit.divider(box);
            LinearLayout line = kit.row();
            kit.pad(line, 16, 10, 16, 10);
            LinearLayout texts = kit.column();
            LinearLayout nameRow = kit.row();
            nameRow.addView(kit.text(bucket.getTitleAr(), 14, kit.ink, true), new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
            kit.hgap(nameRow, 6);
            // Named, so a remaining figure here is never read as consumption.
            nameRow.addView(kit.tag("المتبقي", kit.soft, kit.weak));
            kit.add(texts, nameRow);
            kit.gap(texts, 3);
            kit.add(texts, kit.text(PlanScreen.figureCaption(bucket), 12, kit.weak, false));
            line.addView(texts, new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
            kit.hgap(line, 8);
            line.addView(kit.text(bucket.remainingText(), 14, bucket.negative() ? kit.accentInk : kit.ink, true));
            kit.add(box, line);
        }
        // What has been spent out of a bundle, said the same way the plan tab says it.
        for (ConsumptionCounter counter : group.getCounters()) {
            kit.divider(box);
            LinearLayout line = kit.row();
            kit.pad(line, 16, 10, 16, 10);
            line.addView(kit.text(counter.usedText(), 14, kit.weak, false),
                    new LinearLayout.LayoutParams(0, UiKit.WRAP, 1));
            kit.add(box, line);
        }
        return box;
    }
}
