package org.abueloos.os;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The bell: the kiosk hides Android's notification shade, so this keeps the notifications of the
 * apps on her home screen (only in memory) for the bell, the number on each app and BellActivity. Missed calls,
 * SMS and the agenda are not here: NoticeCenter shows them, with its scam filter. Android gives this
 * access only by adb (provision_phone.sh) or in its own settings (FAMILIA has the button).
 */
public final class Bell extends NotificationListenerService {
    private static volatile Bell instance;
    private static volatile List<StatusBarNotification> all = Collections.emptyList();
    private static String shown = "";

    static boolean granted(Context c) {
        return c.getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(new ComponentName(c, Bell.class));
    }

    /** Her home apps by package: only what she can open is worth a number. */
    static Map<String, Tile> apps(Context c) {
        Map<String, Tile> out = new HashMap<>();
        for (Tile t : Tile.homeTiles(c)) {
            if (t.isExternalApp()) for (String pkg : t.externalPackages) out.put(pkg, t);
        }
        return out;
    }

    /** Newest first. A group's summary counts only when the app sent nothing else in the group. */
    static List<StatusBarNotification> items(Context c) {
        List<StatusBarNotification> now = all;
        if (now.isEmpty()) return now;
        Set<String> packages = apps(c).keySet();
        Set<String> groups = new HashSet<>();
        for (StatusBarNotification n : now) if (!isSummary(n)) groups.add(n.getGroupKey());
        List<StatusBarNotification> out = new ArrayList<>();
        for (StatusBarNotification n : now) {
            if (packages.contains(n.getPackageName()) && !(isSummary(n) && groups.contains(n.getGroupKey()))) out.add(n);
        }
        return out;
    }

    /** How many each home app has, by tile key. */
    static Map<String, Integer> counts(Context c) {
        Map<String, Integer> out = new HashMap<>();
        Map<String, Tile> apps = apps(c);
        for (StatusBarNotification n : items(c)) out.merge(apps.get(n.getPackageName()).key, 1, Integer::sum);
        return out;
    }

    private static boolean isSummary(StatusBarNotification n) {
        return (n.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0;
    }

    static void remove(StatusBarNotification n) {
        Bell b = instance;
        if (b != null) b.cancelNotification(n.getKey());
    }

    /** Every notification of her home apps, the group summaries too. */
    static void removeAll(Context c) {
        Set<String> packages = apps(c).keySet();
        for (StatusBarNotification n : all) if (packages.contains(n.getPackageName())) remove(n);
    }

    @Override
    public void onListenerConnected() {
        instance = this;
        reload();
    }

    @Override
    public void onListenerDisconnected() {
        instance = null;
        publish(new ArrayList<>());
    }

    @Override
    public void onNotificationPosted(StatusBarNotification n) {
        reload();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification n) {
        reload();
    }

    private void reload() {
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (RuntimeException e) { // the access was taken away meanwhile
            active = null;
        }
        List<StatusBarNotification> list = new ArrayList<>();
        // Not clearable: music, downloads, calls and services, which are not news for her.
        if (active != null) for (StatusBarNotification n : active) if (n.isClearable()) list.add(n);
        list.sort((a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        publish(list);
    }

    private void publish(List<StatusBarNotification> list) {
        all = list;
        StringBuilder k = new StringBuilder();
        for (StatusBarNotification n : list) k.append(n.getKey()).append(n.getPostTime()).append(';');
        if (k.toString().equals(shown)) return;
        shown = k.toString();
        sendBroadcast(new Intent(NoticeCenter.ACTION_NOTICES_CHANGED).setPackage(getPackageName()));
    }
}
