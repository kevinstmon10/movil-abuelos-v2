package org.abueloos.os;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The family panel's views (FamilyActivity, RemoteFamilyPanel): kit font and colour tokens, text at
 * 22 sp, every key at least 64 dp tall. The panel is family-only, so its keys wrap long labels.
 */
final class FamilyPanelViews {
    static final int PAD_DP = 16;
    static final int GAP_DP = 10;
    private static final float RADIUS_DP = 16f;

    private FamilyPanelViews() {}

    static LinearLayout.LayoutParams params(Context c, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(c, topDp);
        return lp;
    }

    /** A white key with the ink edge and lip, wrapping text at 22 sp, at least 64 dp tall. */
    static TextView button(Activity a, CharSequence label, Runnable action) {
        TextView b = Ui.text(a, label, Ui.Type.CAPTION, R.color.ink);
        int pad = Ui.dp(a, PAD_DP);
        b.setPadding(pad, Ui.dp(a, 12), pad, Ui.dp(a, 12) + Ui.dp(a, Ui.LIP_DP));
        b.setMinHeight(Ui.dp(a, Ui.MIN_TOUCH_DP));
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        bindKey(b, action);
        return b;
    }

    /**
     * An on/off key: the label on the left, a switch on the right, the whole key one tap target.
     * TalkBack reads it as a switch («activado» / «desactivado»). The label is child 0.
     */
    static LinearLayout toggle(Activity a, CharSequence label, boolean on, Runnable action) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(a, PAD_DP);
        row.setPadding(pad, Ui.dp(a, 8), pad, Ui.dp(a, 8) + Ui.dp(a, Ui.LIP_DP));
        row.setMinimumHeight(Ui.dp(a, Ui.MIN_TOUCH_DP));
        TextView text = Ui.text(a, label, Ui.Type.CAPTION, R.color.ink);
        row.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.Switch sw = new android.widget.Switch(a);
        sw.setChecked(on);
        sw.setClickable(false); // the whole key flips it
        sw.setFocusable(false);
        sw.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sw.setScaleX(1.3f);
        sw.setScaleY(1.3f);
        LinearLayout.LayoutParams swp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        swp.setMarginStart(Ui.dp(a, 12));
        swp.setMarginEnd(Ui.dp(a, 8)); // room for the 1.3x scale, which draws past the switch's own bounds
        row.setClipChildren(false);
        row.addView(sw, swp);
        bindKey(row, action);
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(on);
                info.setText(text.getText());
            }
        });
        return row;
    }

    static void bindKey(View v, Runnable action) {
        Context c = v.getContext();
        int face = c.getColor(R.color.surface);
        int ink = c.getColor(R.color.ink);
        Ui.bindPress(v, Ui.keyDrawable(c, face, ink, Ui.EDGE_DP, ink, Ui.RADIUS_KEY_DP, false, false),
                Ui.keyDrawable(c, face, ink, Ui.EDGE_DP, ink, Ui.RADIUS_KEY_DP, true, false), 0f, action);
    }

    static TextView sectionHeader(Context c, CharSequence title) {
        TextView t = Ui.text(c, title, Ui.Type.BODY, R.color.ink);
        t.setTypeface(Ui.font(c, Ui.WEIGHT_HEAVY));
        t.setPadding(0, Ui.dp(c, 24), 0, Ui.dp(c, 4));
        return t;
    }

    /** Family-facing paragraphs use weight 500 (§4.2). */
    static TextView paragraph(Context c, CharSequence text) {
        TextView t = Ui.text(c, text, Ui.Type.CAPTION, R.color.ink_soft);
        t.setTypeface(Ui.font(c, Ui.WEIGHT_MEDIUM));
        return t;
    }

    /**
     * A card that groups related keys under a title and a one-line hint; add the keys to the card.
     * danger: a red card, for the key that undoes the kiosk.
     */
    static LinearLayout group(Context c, CharSequence title, CharSequence hint, boolean danger) {
        LinearLayout g = new LinearLayout(c);
        g.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(c, PAD_DP);
        g.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(c.getColor(danger ? R.color.danger_soft_bg : R.color.surface));
        bg.setCornerRadius(Ui.dp(c, (int) RADIUS_DP));
        bg.setStroke(Ui.dp(c, 1), c.getColor(danger ? R.color.danger_soft_ink : R.color.disabled_edge));
        g.setBackground(bg);
        TextView t = Ui.text(c, title, Ui.Type.BODY, danger ? R.color.danger_soft_ink : R.color.ink);
        t.setTypeface(Ui.font(c, Ui.WEIGHT_HEAVY));
        t.setAccessibilityHeading(true);
        g.addView(t);
        TextView h = paragraph(c, hint);
        if (danger) h.setTextColor(c.getColor(R.color.danger_soft_ink));
        h.setPadding(0, Ui.dp(c, 4), 0, 0);
        g.addView(h);
        return g;
    }

    /** A coloured information card (state, warnings). */
    static TextView card(Context c, CharSequence text, int bgRes, int inkRes) {
        TextView t = Ui.text(c, text, Ui.Type.CAPTION, inkRes);
        int pad = Ui.dp(c, PAD_DP);
        t.setPadding(pad, pad, pad, pad);
        t.setBackground(Ui.rounded(c, bgRes, RADIUS_DP));
        return t;
    }
}
