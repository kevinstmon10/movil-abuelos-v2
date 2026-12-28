package org.abueloos.os;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A home tile (§5.3, Mosaico): a borderless white key on a soft grey lip holding a line icon
 * and its label in dark text (LLAMAR is a green key; URGENCIA keeps its red pill). An optional green chip («SUENA») sits in
 * the art's top-right corner. The pill text is fixed chrome: it never follows the font scale.
 */
final class TileView extends LinearLayout {
    private static final int INNER_PAD_DP = 4;
    private static final int PILL_PAD_DP = 4;
    private static final int PILL_GAP_DP = 4;
    private static final int APP_ICON_PAD_DP = 2;
    private static final int ICON_PAD_DP = 2;
    private static final float PILL_SP = 26f;
    private static final float WIDE_SP = 36f;
    private static final float PILL_FLOOR_SP = 22f;
    private static final float PILL_FLOOR_TINY_SP = 20f;
    private static final float CHIP_SP = 20f;
    private static final int BADGE_DP = 32;

    /** The installed app's own icon, or null when none of the tile's packages is installed. */
    private static Drawable installedIcon(Context c, Tile tile) {
        for (String pkg : tile.externalPackages) {
            try {
                return c.getPackageManager().getApplicationIcon(pkg);
            } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
                // try the next package
            }
        }
        return null;
    }

    /** chip: a short word on green over the art («SUENA»), or null for none. */
    TileView(Context c, Tile tile, CharSequence chip, Runnable onTap) {
        this(c, tile, chip, 0, false, onTap);
    }

    /**
     * Mosaico: a borderless white key on a soft lip; LLAMAR is green. wide: the art on the left
     * and a bigger label on the right (the first cell of the home grid spans both columns).
     * news: its notifications, in a red badge (0: none).
     */
    TileView(Context c, Tile tile, CharSequence chip, int news, boolean wide, Runnable onTap) {
        super(c);
        setOrientation(wide ? HORIZONTAL : VERTICAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(c, wide ? 10 : INNER_PAD_DP);
        setPadding(pad, pad, pad, pad + Ui.dp(c, Ui.LIP_DP));
        boolean simple = AbueloStore.isTileEnabled(c, "plain_labels", false);
        boolean call = "phone".equals(tile.key);
        String label = tile.label(c);
        boolean shortCamera = tile.label == null && "camera".equals(tile.key) && Ui.shortItalianLabels(c);
        if (shortCamera) label = c.getString(R.string.camera_compact);
        if (simple && tile.label == null && !label.isEmpty() && !tile.stop) {
            if ("youtube".equals(tile.key)) label = "YouTube";
            else if ("whatsapp".equals(tile.key)) label = "WhatsApp";
            else label = label.substring(0,1) + label.substring(1).toLowerCase(Language.locale());
        }

        FrameLayout artBox = new FrameLayout(c);
        artBox.addView(art(c, tile), new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        if (chip != null && chip.length() > 0) {
            artBox.addView(chip(c, chip), new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END));
        }
        TextView pill = pill(c, label, tile.stop, call, wide);
        if (wide) {
            addView(new SquareBox(c, artBox), new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
            LayoutParams plp = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
            plp.setMarginStart(Ui.dp(c, 12));
            addView(pill, plp);
            if (news > 0) addView(badge(c, news));
        } else {
            // At the start when «SUENA» already has the other corner.
            if (news > 0) artBox.addView(badge(c, news), new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | (chip == null ? Gravity.END : Gravity.START)));
            addView(artBox, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
            LayoutParams plp = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 54, 48));
            plp.topMargin = Ui.dp(c, PILL_GAP_DP);
            addView(pill, plp);
        }

        Ui.setDescription(this, shortCamera ? c.getString(R.string.tile_camera) : label);
        String state = chip == null ? "" : chip.toString().toLowerCase(java.util.Locale.ROOT);
        if (news > 0) state = (state.isEmpty() ? "" : state + ", ") + spoken(c, news);
        if (!state.isEmpty()) Ui.setState(this, state);
        int face = c.getColor(call ? R.color.action_go : R.color.surface);
        int lip = c.getColor(call ? R.color.action_go_lip : R.color.tile_lip);
        Ui.bindPress(this,
                Ui.keyDrawable(c, face, face, 0f, lip, Ui.RADIUS_KEY_DP, false, false),
                Ui.keyDrawable(c, face, face, 0f, lip, Ui.RADIUS_KEY_DP, true, false),
                0f, onTap);
    }

    /** Keeps the wide tile's art square: as wide as the tile is tall. */
    private static final class SquareBox extends FrameLayout {
        SquareBox(Context c, View child) {
            super(c);
            addView(child, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int h = MeasureSpec.getSize(heightSpec);
            int spec = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
            super.onMeasure(spec, spec);
        }
    }

    /** Mosaico line icons (the colour is in each file); 0: the tile shows an app icon or its art. */
    private static int symbol(Tile tile) {
        switch (tile.key) {
            case "phone": return R.drawable.mz_phone;
            case "callhome": return R.drawable.mz_callhome;
            case "photos": return R.drawable.mz_photos;
            case "ask": return R.drawable.mz_ask;
            case "radio": return R.drawable.mz_radio;
            case "camera": return R.drawable.mz_camera;
            case "lupa": return R.drawable.mz_lupa;
            case "internet": return R.drawable.mz_internet;
            case Tile.KEY_BLUETOOTH: return R.drawable.mz_bluetooth;
            case "bank": return R.drawable.mz_bank;
            case "sos": return R.drawable.mz_sos;
            case Tile.KEY_MORE: return R.drawable.mz_more;
            default: return 0;
        }
    }

    private static View art(Context c, Tile tile) {
        ImageView img = new ImageView(c);
        // CENTER_INSIDE: icons never grow past their 96 dp, so the tall FOTOS tile is not all icon.
        img.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        img.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int padDp = ICON_PAD_DP;
        int symbol = symbol(tile);
        Drawable installed = symbol == 0 ? installedIcon(c, tile) : null;
        if (symbol != 0) {
            img.setImageResource(symbol);
        } else if (installed != null) {
            img.setImageDrawable(installed);
            padDp = APP_ICON_PAD_DP;
        } else if (tile.customIntent != null || tile.externalPackages.length == 0) {
            // A family web button, or YouTube in the browser.
            img.setImageResource(R.drawable.mz_video);
        } else {
            // An app that is not on the phone (the tap explains it): the phone icon, as before.
            img.setImageResource(R.drawable.mz_phone);
            img.setColorFilter(c.getColor(R.color.ink));
        }
        int p = Ui.dp(c, padDp);
        img.setPadding(p, p, p, p);
        return img;
    }

    /** The label: dark text on the white key, white on LLAMAR, a red pill only for URGENCIA. */
    private static TextView pill(Context c, String label, boolean stop, boolean call, boolean wide) {
        TextView pill = Ui.text(c, label, Ui.Type.LABEL, stop || call ? R.color.on_action : R.color.ink);
        pill.setTypeface(Ui.font(c, Ui.WEIGHT_HEAVY));
        float max = Ui.textPx(c, wide ? WIDE_SP : PILL_SP, false);
        float floor = Ui.textPx(c, Ui.isTiny(c) ? PILL_FLOOR_TINY_SP : PILL_FLOOR_SP, false);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_PX, max);
        pill.setMaxLines(1);
        // A family label too wide even at the floor ends in «…»; a word break would hide the rest
        // and «RADIO NACIONAL» would read «RADIO», like the radio tile.
        pill.setEllipsize(TextUtils.TruncateAt.END);
        pill.setAutoSizeTextTypeUniformWithConfiguration(Math.round(floor), Math.round(max), 1,
                TypedValue.COMPLEX_UNIT_PX);
        pill.setGravity(wide ? Gravity.CENTER_VERTICAL | Gravity.START : Gravity.CENTER);
        int side = Ui.dp(c, PILL_PAD_DP);
        pill.setPadding(side, 0, side, 0);
        if (stop) pill.setBackground(Ui.rounded(c, R.color.action_stop, Ui.RADIUS_PILL_DP));
        pill.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return pill;
    }

    /** «3 notificaciones», for the screen reader. */
    static String spoken(Context c, int news) {
        return c.getResources().getQuantityString(R.plurals.bell_count, news, news).toLowerCase(Language.locale());
    }

    /** The red number of notifications: on tiles, the bell and the cards of BellActivity. */
    static TextView badge(Context c, int news) {
        TextView b = Ui.text(c, news > 99 ? "99+" : String.valueOf(news), Ui.Type.MICRO, R.color.on_action);
        b.setTypeface(Ui.font(c, Ui.WEIGHT_HEAVY));
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.textPx(c, CHIP_SP, false));
        b.setMaxLines(1);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(Ui.dp(c, BADGE_DP));
        b.setMinHeight(Ui.dp(c, BADGE_DP));
        int h = Ui.dp(c, 7);
        b.setPadding(h, 0, h, 0);
        b.setBackground(Ui.rounded(c, R.color.action_stop, BADGE_DP / 2f));
        b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return b;
    }

    private static TextView chip(Context c, CharSequence word) {
        TextView chip = Ui.text(c, word, Ui.Type.MICRO, R.color.on_action);
        chip.setTypeface(Ui.font(c, Ui.WEIGHT_HEAVY));
        chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.textPx(c, CHIP_SP, false));
        chip.setMaxLines(1);
        int h = Ui.dp(c, 10);
        int v = Ui.dp(c, 4);
        chip.setPadding(h, v, h, v);
        chip.setBackground(Ui.rounded(c, R.color.action_go, Ui.RADIUS_PILL_DP));
        chip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return chip;
    }
}
