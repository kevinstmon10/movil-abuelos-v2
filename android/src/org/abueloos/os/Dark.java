package org.abueloos.os;

import android.content.Context;
import android.content.res.Configuration;
import android.widget.LinearLayout;

import java.util.Calendar;

/**
 * Modo noche: every screen loads values-night (dark page, light ink) when it is on, always or by
 * the hours the family set. Each Activity wraps its base context here; HomeActivity recreates
 * itself when the hour crosses into or out of the window.
 */
final class Dark {
    private Dark() {}

    static boolean on(Context c) {
        Calendar now = Calendar.getInstance();
        return FamilyRules.darkNow(AbueloStore.darkMode(c),
                now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE),
                FamilyRules.minutesOfDay(AbueloStore.darkFrom(c)), FamilyRules.minutesOfDay(AbueloStore.darkTo(c)));
    }

    /** The base context with night forced on or off, so the phone's own dark setting never half-applies. */
    static Context wrap(Context base) {
        Configuration conf = new Configuration(base.getResources().getConfiguration());
        int night = on(base) ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        conf.uiMode = (conf.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
        return base.createConfigurationContext(conf);
    }

    /** The night colours this screen was built with. */
    static boolean shown(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** FAMILIA › «Pantalla oscura»: always, or by the hours; changing it redraws FAMILIA in the new colours. */
    static void addPanel(FamilyActivity a, LinearLayout parent, Runnable rerender) {
        String mode = AbueloStore.darkMode(a);
        LinearLayout g = FamilyPanelViews.group(a, a.getString(R.string.family_group_dark),
                a.getString(R.string.family_group_dark_hint), false);
        parent.addView(g, FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP + 6));
        Runnable apply = () -> {
            if (shown(a) != on(a)) a.recreate();
            else rerender.run();
        };
        g.addView(FamilyPanelViews.toggle(a, a.getString(R.string.family_dark_always), "on".equals(mode), () -> {
            AbueloStore.setDarkMode(a, "on".equals(mode) ? "off" : "on");
            apply.run();
        }), FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
        String from = AbueloStore.darkFrom(a), to = AbueloStore.darkTo(a);
        boolean auto = "auto".equals(mode);
        g.addView(FamilyPanelViews.toggle(a, a.getString(R.string.family_dark_auto, from, to), auto, () -> {
            AbueloStore.setDarkMode(a, auto ? "off" : "auto");
            apply.run();
        }), FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
        if (!auto) return;
        g.addView(FamilyPanelViews.button(a, a.getString(R.string.family_kid_change_hours),
                () -> KidPanel.pickTime(a, from, start -> KidPanel.pickTime(a, to, end -> {
                    AbueloStore.setDarkHours(a, start, end);
                    apply.run();
                }))), FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
    }
}
