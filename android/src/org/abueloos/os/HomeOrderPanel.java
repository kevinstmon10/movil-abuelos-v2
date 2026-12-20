package org.abueloos.os;

import android.app.AlertDialog;
import android.content.ClipData;
import android.os.Bundle;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * «Cambiar el orden de los botones»: the home buttons as she sees them, page by page. The family
 * drags a button by its ≡ handle (or a long press anywhere on it) and drops it where it should go;
 * the order is saved on the drop (AbueloStore.setTileOrder, the same order the family cloud sets).
 * TalkBack gets «Subir» / «Bajar» actions instead, since dragging is not possible there.
 */
final class HomeOrderPanel {
    private static final int EDGE_DP = 72;   // drag this close to the dialog's edge to scroll
    private static final int SCROLL_DP = 24; // per drag event while at the edge

    private HomeOrderPanel() {}

    static void show(FamilyActivity a) {
        if (!a.panelOpen()) return;
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, FamilyPanelViews.PAD_DP);
        rows.setPadding(pad, 0, pad, pad);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(rows);
        rows.setOnDragListener((v, e) -> onDrag(a, scroll, rows, e));
        fill(a, rows);
        a.showTracked(new AlertDialog.Builder(a)
                .setTitle(R.string.family_order_title)
                .setView(scroll)
                .setPositiveButton(R.string.family_order_done, null)
                .create());
    }

    /** The rows again from the saved order, with the page headings in their right places. */
    private static void fill(FamilyActivity a, LinearLayout rows) {
        rows.removeAllViews();
        rows.addView(FamilyPanelViews.paragraph(a, a.getString(R.string.family_order_hint)));
        List<Tile> tiles = Tile.homeTiles(a);
        List<String> keys = new ArrayList<>();
        for (Tile t : tiles) keys.add(t.key);
        List<List<String>> pages = Tile.pages(keys);
        int n = 0;
        for (int p = 0; p < pages.size(); p++) {
            if (pages.size() > 1) {
                rows.addView(FamilyPanelViews.sectionHeader(a, a.getString(p == 0
                        ? R.string.family_order_page_home : R.string.family_order_page_more)));
            }
            for (String key : pages.get(p)) {
                if (Tile.KEY_MORE.equals(key)) continue;
                int index = n++;
                rows.addView(row(a, rows, keys, index, tiles.get(index).label(a)),
                        FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
            }
        }
    }

    private static View row(FamilyActivity a, LinearLayout rows, List<String> keys, int index, CharSequence label) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setTag(keys.get(index)); // tile rows carry their key; headings carry none
        int pad = Ui.dp(a, FamilyPanelViews.PAD_DP);
        r.setPadding(pad, Ui.dp(a, 12), pad, Ui.dp(a, 12));
        r.setMinimumHeight(Ui.dp(a, Ui.MIN_TOUCH_DP));
        r.setBackground(Ui.keyDrawable(a, a.getColor(R.color.surface), a.getColor(R.color.ink), Ui.EDGE_DP,
                a.getColor(R.color.ink), Ui.RADIUS_KEY_DP, false, false));
        TextView name = Ui.text(a, label, Ui.Type.CAPTION, R.color.ink);
        r.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView handle = Ui.text(a, "≡", Ui.Type.BODY, R.color.ink_soft);
        handle.setGravity(Gravity.CENTER);
        handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(handle, new LinearLayout.LayoutParams(Ui.dp(a, Ui.MIN_TOUCH_DP), Ui.dp(a, Ui.MIN_TOUCH_DP)));

        // The handle drags at once; anywhere else on the row needs a long press, so scrolling still works.
        handle.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) startDrag(r);
            return true;
        });
        r.setOnLongClickListener(v -> startDrag(r));

        int up = View.generateViewId(), down = View.generateViewId();
        r.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setText(label);
                if (index > 0) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(up,
                        a.getString(R.string.family_order_up, label)));
                if (index < keys.size() - 1) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(down,
                        a.getString(R.string.family_order_down, label)));
            }

            @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
                if (action != up && action != down) return super.performAccessibilityAction(host, action, args);
                if (!a.panelOpen()) return true;
                save(a, FamilyRules.movedOneStep(keys, index, action == up ? -1 : 1));
                fill(a, rows);
                return true;
            }
        });
        return r;
    }

    private static boolean startDrag(View row) {
        row.startDragAndDrop(ClipData.newPlainText("tile", String.valueOf(row.getTag())),
                new View.DragShadowBuilder(row), row, 0);
        row.setAlpha(0.25f); // its place in the list while the shadow follows the finger
        row.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        return true;
    }

    /** While dragging: the row takes the place of the row under the finger; on the end the order is saved. */
    private static boolean onDrag(FamilyActivity a, ScrollView scroll, LinearLayout rows, DragEvent e) {
        if (!(e.getLocalState() instanceof View)) return false;
        View dragged = (View) e.getLocalState();
        switch (e.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED:
                return true;
            case DragEvent.ACTION_DRAG_LOCATION: {
                int y = (int) e.getY();
                View over = rowAt(rows, y);
                if (over != null && over != dragged) {
                    int to = rows.indexOfChild(over);
                    rows.removeView(dragged);
                    rows.addView(dragged, to);
                }
                int inView = y - scroll.getScrollY();
                int edge = Ui.dp(a, EDGE_DP);
                if (inView < edge) scroll.scrollBy(0, -Ui.dp(a, SCROLL_DP));
                else if (inView > scroll.getHeight() - edge) scroll.scrollBy(0, Ui.dp(a, SCROLL_DP));
                return true;
            }
            case DragEvent.ACTION_DRAG_ENDED:
                dragged.setAlpha(1f);
                if (!a.panelOpen()) return true;
                List<String> order = new ArrayList<>();
                for (int i = 0; i < rows.getChildCount(); i++) {
                    Object key = rows.getChildAt(i).getTag();
                    if (key instanceof String) order.add((String) key);
                }
                save(a, order);
                rows.post(() -> fill(a, rows)); // not inside the drag callback: it removes views
                return true;
            default:
                return true;
        }
    }

    /** The tile row under y (in the list's own coordinates), or null over a heading or a gap. */
    private static View rowAt(LinearLayout rows, int y) {
        for (int i = 0; i < rows.getChildCount(); i++) {
            View c = rows.getChildAt(i);
            if (c.getTag() instanceof String && y >= c.getTop() && y < c.getBottom()) return c;
        }
        return null;
    }

    private static void save(FamilyActivity a, List<String> order) {
        AbueloStore.setTileOrder(a, order);
        RemoteState.changed(a); // the home screen redraws in the new order
    }
}
