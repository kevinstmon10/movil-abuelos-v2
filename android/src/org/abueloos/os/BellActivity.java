package org.abueloos.os;

import android.app.Activity;
import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** «NOTIFICACIONES»: what her home apps notified (Bell), one big card per app, 2 per page. A tap opens the app. */
public final class BellActivity extends Activity {
    /** Modo noche: this screen loads the night colours when Dark says so. */
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Dark.wrap(base));
    }

    private static final int PAGE_SIZE = 2;
    private static final int ICON_DP = 44;

    private int page = 0;
    private LinearLayout cards;
    private PagerBar pager;
    private Key clear;

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            fill();
            // The cards may have moved under her finger.
            GuardedRoot.lock(BellActivity.this, Ui.LOCK_AFTER_REBUILD_MS);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.onBack(this, () -> Ui.goHome(this));
        LinearLayout content = Ui.screen(this, R.string.bell_title, false);
        int gap = Ui.gapPx(this);
        cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        content.addView(cards, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        pager = new PagerBar(this, false, index -> {
            page = index;
            fill();
            GuardedRoot.lock(this, Ui.LOCK_AFTER_REBUILD_MS);
        });
        content.addView(pager, row(PagerBar.heightPx(this, false), gap));
        clear = Ui.key(this, Key.Kind.NEUTRAL, Key.Size.SECONDARY, R.drawable.ic_check,
                getString(R.string.bell_clear), null, () -> Bell.removeAll(this));
        content.addView(clear, row(Key.Size.SECONDARY.heightPx(this), gap));
        content.addView(Ui.buildHomeButton(this), row(LinearLayout.LayoutParams.WRAP_CONTENT, gap));
    }

    private static LinearLayout.LayoutParams row(int height, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height);
        lp.topMargin = top;
        return lp;
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter f = new IntentFilter(NoticeCenter.ACTION_NOTICES_CHANGED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(changes, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(changes, f);
        }
        fill();
    }

    @Override
    protected void onStop() {
        super.onStop();
        unregisterReceiver(changes);
    }

    @Override
    public void onBackPressed() {
        Ui.dispatchBack(this);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        return Ui.blockVolumeKeys(this, event) || super.dispatchKeyEvent(event);
    }

    private void fill() {
        // By app, the one with the newest notification first (items come newest first).
        Map<String, Tile> apps = Bell.apps(this);
        Map<Tile, List<StatusBarNotification>> byApp = new LinkedHashMap<>();
        for (StatusBarNotification n : Bell.items(this)) {
            byApp.computeIfAbsent(apps.get(n.getPackageName()), k -> new ArrayList<>()).add(n);
        }
        List<Tile> list = new ArrayList<>(byApp.keySet());
        int pages = Math.max(1, (list.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.min(page, pages - 1);
        cards.removeAllViews();
        if (list.isEmpty()) {
            TextView none = Ui.autoText(this, getString(R.string.bell_none), Ui.Type.LABEL, R.color.ink, 2);
            none.setGravity(Gravity.CENTER);
            cards.addView(none, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            for (int slot = 0; slot < PAGE_SIZE; slot++) {
                int i = page * PAGE_SIZE + slot;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
                if (slot > 0) lp.topMargin = Ui.gapPx(this);
                cards.addView(i < list.size() ? card(list.get(i), byApp.get(list.get(i))) : new Space(this), lp);
            }
        }
        clear.setVisibility(list.isEmpty() ? View.INVISIBLE : View.VISIBLE);
        pager.setVisibility(pages > 1 ? View.VISIBLE : View.INVISIBLE);
        pager.setPage(page, pages);
    }

    /** Icon, app and its number; under it the newest ones: who or what, the time and the text. */
    private View card(Tile tile, List<StatusBarNotification> items) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 12);
        card.setPadding(pad, Ui.dp(this, 6), pad, Ui.dp(this, 6 + Ui.LIP_DP));

        PackageManager pm = getPackageManager();
        String app = items.get(0).getPackageName();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        try {
            icon.setImageDrawable(pm.getApplicationIcon(app));
            app = pm.getApplicationLabel(pm.getApplicationInfo(app, 0)).toString();
        } catch (PackageManager.NameNotFoundException ignored) {} // just uninstalled: its card goes in a moment
        int size = Ui.dp(this, ICON_DP);
        head.addView(icon, new LinearLayout.LayoutParams(size, size));
        TextView name = line(app, Ui.Type.LABEL, R.color.ink);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nlp.setMarginStart(pad);
        head.addView(name, nlp);
        head.addView(TileView.badge(this, items.size()));
        card.addView(head);

        StringBuilder spoken = new StringBuilder(app).append(", ").append(TileView.spoken(this, items.size())).append(". ");
        for (StatusBarNotification n : items.subList(0, Math.min(Ui.isTiny(this) ? 1 : 2, items.size()))) {
            Bundle x = n.getNotification().extras;
            CharSequence title = x.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = x.getCharSequence(Notification.EXTRA_TEXT);
            if (TextUtils.isEmpty(title)) { title = text; text = null; }
            if (title == null) title = "";
            String when = new SimpleDateFormat("HH:mm", Language.locale()).format(new Date(n.getPostTime()));
            LinearLayout first = new LinearLayout(this);
            first.setGravity(Gravity.CENTER_VERTICAL);
            first.addView(line(title, Ui.Type.BODY, R.color.ink),
                    new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView time = line(when, Ui.Type.MICRO, R.color.ink_soft);
            time.setPadding(pad, 0, 0, 0);
            first.addView(time);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            flp.topMargin = Ui.dp(this, 6);
            card.addView(first, flp);
            if (!TextUtils.isEmpty(text)) card.addView(line(text, Ui.Type.CAPTION, R.color.ink_soft));
            spoken.append(when).append(", ").append(title).append(". ").append(text == null ? "" : text + ". ");
        }

        Ui.setDescription(card, spoken.toString());
        int face = getColor(R.color.surface);
        int lip = getColor(R.color.tile_lip);
        Ui.bindPress(card, Ui.keyDrawable(this, face, face, 0f, lip, Ui.RADIUS_KEY_DP, false, false),
                Ui.keyDrawable(this, face, face, 0f, lip, Ui.RADIUS_KEY_DP, true, false), 0f, () -> open(tile, items));
        return card;
    }

    private TextView line(CharSequence s, Ui.Type type, int color) {
        TextView t = Ui.text(this, s.toString().replace('\n', ' '), type, color);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /** The same limits as the app's own home button: kid mode, and no bank during a call. */
    private void open(Tile tile, List<StatusBarNotification> items) {
        String blocked = KidMode.blockedReason(this, tile, tile.label(this));
        if (blocked == null && tile.isBank() && StatusCenter.isInCall(this)) blocked = getString(R.string.home_vishing_block);
        if (blocked != null) {
            Sheet.message(this, R.drawable.ic_shield, null, blocked);
            return;
        }
        Intent i = tile.launchIntent(this);
        if (i == null) return;
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        // Seen: Android's own shade also drops these when they are opened.
        for (StatusBarNotification n : items) {
            if ((n.getNotification().flags & Notification.FLAG_AUTO_CANCEL) != 0) Bell.remove(n);
        }
    }
}
