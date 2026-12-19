package io.github.stardust.myvodafone.ui;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

import io.github.stardust.myvodafone.LineIcon;
import io.github.stardust.myvodafone.R;

/**
 * The app's single set of view builders: type, colour, spacing, cards and controls. Every screen is
 * assembled from these, so the three tabs and the sign-in screen share one visual language.
 */
public final class UiKit {
    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    public static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    /** A header's overflow control, given the anchor it should open next to. */
    public interface MenuClick {
        void run(View anchor);
    }

    private final Activity activity;
    public final boolean dark;
    public final int bg, card, glass, ink, weak, soft, line, accent, onAccent, accentInk, accentWash;
    private final Typeface arabicRegular, arabicBold;
    /** The scroll view most recently built, so the host can keep and restore its position. */
    public ScrollView scroll;

    public UiKit(Activity activity) {
        this.activity = activity;
        dark = (activity.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        bg = color(R.color.vf_bg);
        card = color(R.color.vf_card);
        glass = color(R.color.vf_glass);
        ink = color(R.color.vf_text);
        weak = color(R.color.vf_muted);
        soft = color(R.color.vf_soft);
        line = color(R.color.vf_stroke);
        accent = color(R.color.vf_primary);
        onAccent = color(R.color.vf_on_primary);
        accentInk = color(R.color.vf_accent_text);
        accentWash = color(R.color.vf_tint);
        arabicRegular = loadArabicFont(R.font.noto_arabic_regular);
        arabicBold = loadArabicFont(R.font.noto_arabic_bold);
    }

    public int dp(float value) {
        return Math.round(activity.getResources().getDisplayMetrics().density * value);
    }

    public int color(int res) {
        return activity.getColor(res);
    }

    public LinearLayout column() {
        LinearLayout out = new LinearLayout(activity);
        out.setOrientation(LinearLayout.VERTICAL);
        out.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return out;
    }

    public LinearLayout row() {
        LinearLayout out = new LinearLayout(activity);
        out.setOrientation(LinearLayout.HORIZONTAL);
        out.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        out.setGravity(Gravity.CENTER_VERTICAL);
        out.setBaselineAligned(false);
        return out;
    }

    public void add(LinearLayout list, View item) {
        list.addView(item, new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    public void addInline(LinearLayout list, View item) {
        list.addView(item, new LinearLayout.LayoutParams(WRAP, WRAP));
    }

    public void gap(LinearLayout list, int size) {
        list.addView(new View(activity), new LinearLayout.LayoutParams(1, dp(size)));
    }

    public void hgap(LinearLayout list, int size) {
        list.addView(new View(activity), new LinearLayout.LayoutParams(dp(size), 1));
    }

    public void stretch(LinearLayout list) {
        list.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1));
    }

    public void divider(LinearLayout list) {
        View v = new View(activity);
        v.setBackgroundColor(line);
        list.addView(v, new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(0.5f))));
    }

    public void pad(View view, int start, int top, int end, int bottom) {
        view.setPaddingRelative(dp(start), dp(top), dp(end), dp(bottom));
    }

    public void card(View view) {
        view.setBackground(round(card, 26));
        view.setElevation(dp(dark ? 0 : 2));
        if (!dark && Build.VERSION.SDK_INT >= 28) {
            view.setOutlineAmbientShadowColor(0x66000000);
            view.setOutlineSpotShadowColor(0x66000000);
        }
        view.setClipToOutline(true);
    }

    public void action(View view, Runnable click) {
        view.setFocusable(true);
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x22FFFFFF : 0x18000000),
                null, round(Color.WHITE, 18)));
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

    public GradientDrawable round(int fill, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radius));
        return d;
    }

    public GradientDrawable stroke(int fill, int border, int width, int radius) {
        GradientDrawable d = round(fill, radius);
        d.setStroke(dp(width), border);
        return d;
    }

    public TextView text(String label, float size, int shade, boolean strong) {
        TextView v = new TextView(activity);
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

    public TextView center(String label, float size, int shade, boolean strong) {
        TextView v = text(label, size, shade, strong);
        v.setGravity(Gravity.CENTER);
        v.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        return v;
    }

    public void centeredView(LinearLayout column, View item) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) item.getLayoutParams();
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        column.addView(item, lp);
    }

    public TextView button(String label, boolean primary, Runnable callback) {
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

    public TextView tag(String label, int fill, int foreground) {
        TextView chip = center(label, 12, foreground, true);
        chip.setBackground(round(fill, 12));
        pad(chip, 11, 5, 11, 5);
        chip.setMinimumHeight(dp(35));
        return chip;
    }

    public TextView pill(String label, int fill, int foreground, int height, int radius, Runnable callback) {
        TextView control = center(label, 15, foreground, true);
        control.setMinimumHeight(dp(height));
        control.setBackground(round(fill, radius));
        pad(control, 15, 6, 15, 6);
        action(control, callback);
        return control;
    }

    public TextView link(String label, Runnable callback) {
        TextView out = text(label, 13, accentInk, true);
        out.setMinHeight(dp(46));
        action(out, callback);
        return out;
    }

    /** A pill that says the tap leaves the app for the operator's own site. */
    public View externalPill(String label, int fill, int foreground, int height, int radius, Runnable callback) {
        LinearLayout box = row();
        box.setGravity(Gravity.CENTER);
        box.setBackground(round(fill, radius));
        box.setMinimumHeight(dp(height));
        box.setContentDescription(label);
        pad(box, 14, 6, 12, 6);
        addInline(box, text(label, 15, foreground, true));
        hgap(box, 5);
        box.addView(new LineIcon(activity, "external", foreground), new LinearLayout.LayoutParams(dp(15), dp(15)));
        action(box, callback);
        return box;
    }

    public View externalButton(String label, Runnable callback) {
        return externalPill(label, accent, onAccent, 50, 26, callback);
    }

    public LinearLayout note(String icon, String info) {
        LinearLayout note = row();
        note.setGravity(Gravity.CENTER_VERTICAL);
        note.setBackground(stroke(bg, line, 1, 26));
        pad(note, 17, 12, 17, 12);
        note.addView(new LineIcon(activity, icon, weak), new LinearLayout.LayoutParams(dp(18), dp(18)));
        hgap(note, 12);
        note.addView(text(info, 12, weak, false), new LinearLayout.LayoutParams(0, WRAP, 1));
        return note;
    }

    public FrameLayout iconBubble(String glyph, int background, int foreground, int size, int iconSize) {
        FrameLayout circle = new FrameLayout(activity);
        circle.setBackground(round(background, glyph.equals("user") || glyph.equals("dots") || glyph.equals("right")
                ? size / 2 : Math.round(size * 0.35f)));
        circle.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        circle.addView(new LineIcon(activity, glyph, foreground),
                new FrameLayout.LayoutParams(dp(iconSize), dp(iconSize), Gravity.CENTER));
        return circle;
    }

    public void section(LinearLayout column, String label) {
        gap(column, 19);
        TextView title = text(label, 18, ink, true);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        add(column, title);
        gap(column, 12);
    }

    public void listItem(LinearLayout list, String glyph, String title, String detail, String value,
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
            entry.addView(new LineIcon(activity, "left", weak), new LinearLayout.LayoutParams(dp(16), dp(16)));
            action(entry, callback);
        }
        add(list, entry);
    }

    public LinearLayout empty(String title, String description, String glyph) {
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

    public LinearLayout header(String label, boolean back, MenuClick action, Runnable backAction) {
        LinearLayout bar = row();
        bar.setMinimumHeight(dp(back ? 70 : 69));
        if (back) {
            FrameLayout arrow = iconBubble("right", card, ink, 42, 19);
            arrow.setContentDescription("رجوع");
            arrow.setElevation(dp(dark ? 0 : 2));
            action(arrow, backAction);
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

    public LinearLayout scroller(FrameLayout parent, int margin, int bottom) {
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setClipToPadding(false);
        scrollView.setFillViewport(false);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        pad(scrollView, 0, 0, 0, bottom);
        LinearLayout content = column();
        content.setClipChildren(false);
        content.setClipToPadding(false);
        pad(content, margin, 25, margin, 5);
        scrollView.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));
        parent.addView(scrollView, new FrameLayout.LayoutParams(MATCH, MATCH));
        scroll = scrollView;
        return content;
    }

    private Typeface loadArabicFont(int res) {
        if (Build.VERSION.SDK_INT >= 26) return activity.getResources().getFont(res);
        return Typeface.create("sans-serif", res == R.font.noto_arabic_bold ? Typeface.BOLD : Typeface.NORMAL);
    }
}
