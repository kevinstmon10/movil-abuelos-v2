package org.abueloos.os;

import android.app.AppOpsManager;
import android.app.admin.DevicePolicyManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Process;
import android.util.Log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Kid mode: EasyOS for a child. Bed and school hours (only calls and the camera), minutes a day
 * per app, calls only with contacts. Apps over their time or in quiet hours are suspended by the
 * Device Owner and lifted again by the same tick (AbueloCoreService, every 30 s).
 */
final class KidMode {
    private static final String TAG = "EasyKid";
    /** Home keys that work in quiet hours: calling, the camera, and paging. */
    private static final Set<String> ALWAYS_OPEN = new HashSet<>(Arrays.asList(
            "phone", "camera", "callhome", Tile.KEY_MORE));
    /** Never suspended, whatever the home screen holds. */
    private static final Set<String> NEVER_SUSPEND = new HashSet<>(Arrays.asList(
            "org.abueloos.os", "com.android.settings", "com.android.vending", "com.android.phone",
            "com.android.dialer", "com.google.android.dialer", "com.samsung.android.dialer"));

    static final int[] LIMIT_CHOICES = {0, 15, 30, 60, 120};

    private KidMode() {}

    static boolean on(Context c) {
        return AbueloStore.kidMode(c);
    }

    /**
     * EasyOS sets the hours and the minutes per app only as Device Owner. Without it (installed
     * with SIN_DUENO=1 beside Family Link) Family Link sets them, and EasyOS blocks nothing.
     */
    static boolean controlsTime(Context c) {
        return on(c) && AbueloDeviceAdminReceiver.isDeviceOwner(c);
    }

    /** The senior text, or the kid one in kid mode. */
    static String text(Context c, int seniorRes, int kidRes) {
        return c.getString(on(c) ? kidRes : seniorRes);
    }

    /** "bed", "school" or null: the quiet window active now. */
    static String quietWindowNow(Context c) {
        if (!controlsTime(c)) return null;
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int day = now.get(Calendar.DAY_OF_WEEK);
        boolean weekday = day != Calendar.SATURDAY && day != Calendar.SUNDAY;
        for (String which : new String[]{"bed", "school"}) {
            if (!AbueloStore.kidWindowOn(c, which) || ("school".equals(which) && !weekday)) continue;
            if (FamilyRules.inWindow(minute, FamilyRules.minutesOfDay(AbueloStore.kidWindowFrom(c, which)),
                    FamilyRules.minutesOfDay(AbueloStore.kidWindowTo(c, which)))) return which;
        }
        return null;
    }

    /** Why this home button cannot open now (shown to the child), or null. */
    static String blockedReason(Context c, Tile tile, String appName) {
        if (!on(c)) return null;
        String window = quietWindowNow(c);
        if (window != null && !ALWAYS_OPEN.contains(tile.key)) {
            return c.getString("bed".equals(window) ? R.string.kid_blocked_bed : R.string.kid_blocked_school);
        }
        if (tile.isExternalApp() && controlsTime(c)) {
            String pkg = tile.externalPackages[0];
            int limit = AbueloStore.appLimitMinutes(c, pkg);
            if (limit > 0 && FamilyRules.limitReached(usedTodayMs(c).getOrDefault(pkg, 0L), limit)) {
                return c.getString(R.string.kid_blocked_limit, appName);
            }
        }
        return null;
    }

    /** The contact LLAMAR A … calls: the first one the family saved with a phone (never a placeholder). */
    static AbueloStore.ContactItem homeContact(Context c) {
        for (AbueloStore.ContactItem p : AbueloStore.storedContacts(c)) {
            if (p.phone != null && !p.phone.trim().isEmpty()) return p;
        }
        return null;
    }

    /** Outgoing calls in kid mode: contacts and emergency numbers only. */
    static boolean mayCall(Context c, String number) {
        return !on(c) || TelecomHelper.isEmergencyNumber(number) || AbueloStore.findContactByNumber(c, number) != null;
    }

    /** The external apps on her home screen (WhatsApp, YouTube, the family's app buttons). */
    static Map<String, String> homeApps(Context c) {
        Map<String, String> apps = new LinkedHashMap<>();
        for (Tile t : Tile.homeTiles(c)) {
            if (!t.isExternalApp() || NEVER_SUSPEND.contains(t.externalPackages[0])) continue;
            apps.put(t.externalPackages[0], PackageOps.appLabel(c, t.externalPackages[0]));
        }
        return apps;
    }

    static boolean canMeasure(Context c) {
        AppOpsManager ops = c.getSystemService(AppOpsManager.class);
        return ops != null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    /** Foreground time of every app since midnight; empty without the usage permission. */
    static Map<String, Long> usedTodayMs(Context c) {
        if (!canMeasure(c)) return Collections.emptyMap();
        Calendar midnight = Calendar.getInstance();
        midnight.set(Calendar.HOUR_OF_DAY, 0);
        midnight.set(Calendar.MINUTE, 0);
        midnight.set(Calendar.SECOND, 0);
        midnight.set(Calendar.MILLISECOND, 0);
        long now = System.currentTimeMillis();
        List<Long> times = new ArrayList<>();
        List<String> pkgs = new ArrayList<>();
        List<Integer> types = new ArrayList<>();
        try {
            UsageEvents events = c.getSystemService(UsageStatsManager.class)
                    .queryEvents(midnight.getTimeInMillis(), now);
            UsageEvents.Event e = new UsageEvents.Event();
            while (events.getNextEvent(e)) {
                int type = e.getEventType();
                if (type != FamilyRules.EVENT_RESUMED && type != FamilyRules.EVENT_PAUSED
                        && type != FamilyRules.EVENT_SCREEN_OFF) continue;
                times.add(e.getTimeStamp());
                pkgs.add(e.getPackageName());
                types.add(type);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "usage events", e);
            return Collections.emptyMap();
        }
        long[] t = new long[times.size()];
        int[] ty = new int[types.size()];
        for (int i = 0; i < t.length; i++) {
            t[i] = times.get(i);
            ty[i] = types.get(i);
        }
        return FamilyRules.foregroundMs(t, pkgs.toArray(new String[0]), ty, now);
    }

    /** Suspends what must be paused now and lifts what kid mode paused before; off: lifts all. */
    static void enforce(Context c) {
        if (!AbueloDeviceAdminReceiver.isDeviceOwner(c)) return;
        Set<String> wanted = new HashSet<>();
        if (on(c)) {
            Map<String, String> apps = homeApps(c);
            if (quietWindowNow(c) != null) {
                wanted.addAll(apps.keySet());
            } else {
                Map<String, Long> used = usedTodayMs(c);
                for (String pkg : apps.keySet()) {
                    if (FamilyRules.limitReached(used.getOrDefault(pkg, 0L), AbueloStore.appLimitMinutes(c, pkg))) {
                        wanted.add(pkg);
                    }
                }
            }
        }
        Set<String> had = AbueloStore.kidSuspended(c);
        if (wanted.equals(had)) return;
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        Set<String> lift = new HashSet<>(had);
        lift.removeAll(wanted);
        Set<String> now = new HashSet<>(had);
        try {
            if (!lift.isEmpty()) {
                dpm.setPackagesSuspended(AbueloDeviceAdminReceiver.component(c), lift.toArray(new String[0]), false);
                now.removeAll(lift);
            }
            Set<String> add = new HashSet<>(wanted);
            add.removeAll(had);
            if (!add.isEmpty()) {
                String[] failed = dpm.setPackagesSuspended(AbueloDeviceAdminReceiver.component(c),
                        add.toArray(new String[0]), true);
                add.removeAll(Arrays.asList(failed));
                now.addAll(add);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "suspend", e);
        }
        AbueloStore.setKidSuspended(c, now);
    }
}
