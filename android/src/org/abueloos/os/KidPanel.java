package org.abueloos.os;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.provider.Settings;
import android.widget.LinearLayout;

import java.util.Map;

/** FAMILIA › «Para quién es»: the kid mode switch, and with it the minutes per app and quiet hours. */
final class KidPanel {
    private KidPanel() {}

    static void add(FamilyActivity a, LinearLayout parent, Runnable rerender) {
        boolean kid = AbueloStore.kidMode(a);
        LinearLayout mode = group(a, parent, R.string.family_group_mode, R.string.family_group_mode_hint);
        mode.addView(FamilyPanelViews.toggle(a, a.getString(R.string.family_toggle_kid), kid, () -> {
            AbueloStore.setKidMode(a, !kid);
            RemoteState.changed(a);
            new Thread(() -> KidMode.enforce(a.getApplicationContext()), "kid-enforce").start();
            rerender.run();
        }), FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
        if (!kid) return;
        if (!KidMode.controlsTime(a)) {
            mode.addView(FamilyPanelViews.paragraph(a, a.getString(R.string.family_kid_family_link)),
                    FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
            return;
        }

        LinearLayout time = group(a, parent, R.string.family_group_kid_time, R.string.family_group_kid_time_hint);
        if (!KidMode.canMeasure(a)) {
            time.addView(FamilyPanelViews.paragraph(a, a.getString(R.string.family_kid_usage_perm_hint)),
                    FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
            button(a, time, a.getString(R.string.family_kid_usage_perm),
                    () -> a.openSettingsScreen(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        }
        Map<String, String> apps = KidMode.homeApps(a);
        if (apps.isEmpty()) {
            time.addView(FamilyPanelViews.paragraph(a, a.getString(R.string.family_kid_no_apps)),
                    FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
        }
        Map<String, Long> used = KidMode.usedTodayMs(a);
        for (Map.Entry<String, String> app : apps.entrySet()) {
            int limit = AbueloStore.appLimitMinutes(a, app.getKey());
            long minutes = used.getOrDefault(app.getKey(), 0L) / 60_000L;
            button(a, time, a.getString(R.string.family_kid_limit_row, app.getValue(), limitText(a, limit), minutes),
                    () -> pickLimit(a, app.getKey(), app.getValue(), rerender));
        }

        LinearLayout hours = group(a, parent, R.string.family_group_kid_hours, R.string.family_group_kid_hours_hint);
        window(a, hours, "bed", R.string.family_kid_bed, rerender);
        window(a, hours, "school", R.string.family_kid_school, rerender);
    }

    private static void window(FamilyActivity a, LinearLayout col, String which, int labelRes, Runnable rerender) {
        boolean on = AbueloStore.kidWindowOn(a, which);
        String from = AbueloStore.kidWindowFrom(a, which), to = AbueloStore.kidWindowTo(a, which);
        col.addView(FamilyPanelViews.toggle(a, a.getString(labelRes, from, to), on, () -> {
            AbueloStore.setKidWindowOn(a, which, !on);
            new Thread(() -> KidMode.enforce(a.getApplicationContext()), "kid-enforce").start();
            rerender.run();
        }), FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
        if (!on) return;
        button(a, col, a.getString(R.string.family_kid_change_hours),
                () -> pickTime(a, from, picked -> pickTime(a, to, end -> {
                    AbueloStore.setKidWindow(a, which, picked, end);
                    new Thread(() -> KidMode.enforce(a.getApplicationContext()), "kid-enforce").start();
                    rerender.run();
                })));
    }

    interface OnTime { void picked(String hm); }

    static void pickTime(FamilyActivity a, String current, OnTime done) {
        int mins = Math.max(0, FamilyRules.minutesOfDay(current));
        a.showTracked(new TimePickerDialog(a, (picker, h, m) -> {
            String t = FamilyRules.timeHm(h, m);
            if (t != null && a.panelOpen()) done.picked(t);
        }, mins / 60, mins % 60, true));
    }

    private static void pickLimit(FamilyActivity a, String pkg, String name, Runnable rerender) {
        String[] labels = new String[KidMode.LIMIT_CHOICES.length];
        for (int i = 0; i < labels.length; i++) labels[i] = limitText(a, KidMode.LIMIT_CHOICES[i]);
        a.showTracked(new AlertDialog.Builder(a)
                .setTitle(a.getString(R.string.family_kid_limit_title, name))
                .setItems(labels, (d, which) -> {
                    if (!a.panelOpen()) return;
                    AbueloStore.setAppLimitMinutes(a, pkg, KidMode.LIMIT_CHOICES[which]);
                    new Thread(() -> KidMode.enforce(a.getApplicationContext()), "kid-enforce").start();
                    rerender.run();
                })
                .setNegativeButton(R.string.family_cancel, null)
                .create());
    }

    private static String limitText(FamilyActivity a, int minutes) {
        return minutes <= 0 ? a.getString(R.string.family_kid_no_limit) : a.getString(R.string.family_kid_minutes, minutes);
    }

    private static LinearLayout group(FamilyActivity a, LinearLayout parent, int titleRes, int hintRes) {
        LinearLayout g = FamilyPanelViews.group(a, a.getString(titleRes), a.getString(hintRes), false);
        parent.addView(g, FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP + 6));
        return g;
    }

    private static void button(FamilyActivity a, LinearLayout col, String label, Runnable action) {
        col.addView(FamilyPanelViews.button(a, label, action), FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
    }
}
