package org.abueloos.os;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * «BLUETOOTH»: headphones and speakers in a list that scrolls, the connected one
 * first in a big green card. Opening it switches Bluetooth on
 * and searches; a tap on a new one pairs it. Android lets only its own Settings connect a paired
 * device, so for those this screen restarts Bluetooth (Android then reconnects the last one) and
 * says to switch the device off and on, which makes it connect by itself.
 */
@SuppressWarnings({"deprecation", "MissingPermission"}) // every entry goes through allowed()
public final class BluetoothActivity extends Activity {
    /** Modo noche: this screen loads the night colours when Dark says so. */
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Dark.wrap(base));
    }

    private static final int REQUEST = 1;
    /** Headphones that have not connected this long after pairing need switching off and on. */
    private static final long CONNECT_WAIT_MS = 12_000L;

    /** This screen is open: the kiosk lets Android's own pairing dialog (com.android.settings) show. */
    static volatile boolean open = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, BluetoothDevice> found = new LinkedHashMap<>();
    private final Map<Integer, BluetoothProfile> profiles = new LinkedHashMap<>();
    private BluetoothAdapter adapter;
    private boolean registered = false;
    private boolean restarting = false;
    private boolean asked = false;
    private BluetoothDevice waiting;

    private TextView status;
    private LinearLayout cards;
    private ScrollView scroll;
    private Key search;

    private final Runnable gaveUp = () -> {
        BluetoothDevice d = waiting;
        waiting = null;
        if (d != null && !connected(d)) say(getString(R.string.bt_switch_on, name(d)));
        fill();
    };

    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (allowed()) onEvent(intent);
        }
    };

    private final BluetoothProfile.ServiceListener proxies = new BluetoothProfile.ServiceListener() {
        @Override
        public void onServiceConnected(int profile, BluetoothProfile proxy) {
            if (!open) {
                adapter.closeProfileProxy(profile, proxy);
                return;
            }
            profiles.put(profile, proxy);
            fill();
        }

        @Override
        public void onServiceDisconnected(int profile) {
            profiles.remove(profile);
            if (open) fill();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        BluetoothManager manager = getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
        Ui.onBack(this, () -> Ui.goHome(this));

        LinearLayout content = Ui.screen(this, R.string.tile_bluetooth, false);
        int gap = Ui.gapPx(this);
        status = Ui.autoText(this, "", Ui.Type.BODY, R.color.ink, 3);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        content.addView(status, row(Ui.dp(this, 88, 76), 0));
        cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.topMargin = gap;
        scroll = new ScrollView(this);
        scroll.setScrollbarFadingEnabled(false); // always in sight: it says there is more below
        scroll.setScrollBarSize(Ui.dp(this, 8));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scroll.setVerticalScrollbarThumbDrawable(Ui.rounded(this, R.color.ink_soft, 4)); // Android's is too pale
        }
        scroll.addView(cards);
        content.addView(scroll, clp);
        search = Ui.key(this, Key.Kind.NEUTRAL, Key.Size.SECONDARY, R.drawable.ic_search,
                getString(R.string.bt_search), null, this::startSearch);
        content.addView(search, row(Key.Size.SECONDARY.heightPx(this), gap));
        content.addView(Ui.buildHomeButton(this), row(LinearLayout.LayoutParams.WRAP_CONTENT, gap));
        fill();
    }

    private static LinearLayout.LayoutParams row(int height, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height);
        lp.topMargin = top;
        return lp;
    }

    @Override
    public void onBackPressed() {
        Ui.dispatchBack(this);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        return Ui.blockVolumeKeys(this, event) || super.dispatchKeyEvent(event);
    }

    @Override
    protected void onStart() {
        super.onStart();
        open = true;
        AbueloDeviceAdminReceiver.enforceKioskShield(this);
        if (adapter == null) {
            say(getString(R.string.bt_missing));
            return;
        }
        if (allowed()) begin();
        else if (!asked) {
            asked = true;
            requestPermissions(needed(), REQUEST);
        } else say(getString(R.string.bt_no_permission));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (!open || registered) return;
        if (allowed()) begin();
        else say(getString(R.string.bt_no_permission));
    }

    @Override
    protected void onStop() {
        super.onStop();
        open = false;
        AbueloDeviceAdminReceiver.enforceKioskShield(this);
        handler.removeCallbacksAndMessages(null);
        waiting = null;
        if (!registered) return;
        registered = false;
        unregisterReceiver(events);
        if (!allowed()) return;
        adapter.cancelDiscovery();
        if (restarting) adapter.enable(); // never leave it off half way through a restart
        restarting = false;
        for (Map.Entry<Integer, BluetoothProfile> p : profiles.entrySet()) {
            adapter.closeProfileProxy(p.getKey(), p.getValue());
        }
        profiles.clear();
    }

    /** Android 12 and later: the two «nearby devices» permissions; before that, searching needs the location one. */
    private static String[] needed() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN}
                : new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private boolean allowed() {
        for (String p : needed()) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    private void begin() {
        IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        f.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        // Exported: Android's Bluetooth is a separate app. Only the system may send these actions.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(events, f, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(events, f);
        }
        registered = true;
        adapter.getProfileProxy(this, proxies, BluetoothProfile.A2DP);
        adapter.getProfileProxy(this, proxies, BluetoothProfile.HEADSET);
        startSearch();
    }

    private void startSearch() {
        if (adapter == null || !registered || restarting) return;
        if (!adapter.isEnabled()) {
            say(getString(R.string.bt_turning_on));
            // Android 13 and later: only the Device Owner may switch it on without asking.
            if (!adapter.enable()) startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            return; // STATE_ON starts the search
        }
        found.clear();
        if (adapter.startDiscovery()) say(getString(R.string.bt_searching));
        else say(getString(R.string.bt_search_failed));
        fill();
    }

    private void onEvent(Intent intent) {
        BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        String action = String.valueOf(intent.getAction());
        switch (action) {
            case BluetoothAdapter.ACTION_STATE_CHANGED:
                int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
                if (state == BluetoothAdapter.STATE_OFF && restarting) {
                    adapter.enable();
                } else if (state == BluetoothAdapter.STATE_ON) {
                    if (restarting) restarting = false; // no search: it would slow the reconnection
                    else startSearch();
                }
                break;
            case BluetoothDevice.ACTION_FOUND:
                if (d != null && d.getBondState() == BluetoothDevice.BOND_NONE && isAudio(d) && d.getName() != null) {
                    found.put(d.getAddress(), d);
                }
                break;
            case BluetoothAdapter.ACTION_DISCOVERY_FINISHED:
                if (waiting == null) {
                    say(getString(found.isEmpty() ? R.string.bt_none_new : R.string.bt_pick));
                }
                break;
            case BluetoothDevice.ACTION_BOND_STATE_CHANGED:
                int bond = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
                if (d == null || !d.equals(waiting)) break;
                if (bond == BluetoothDevice.BOND_BONDED) {
                    found.remove(d.getAddress());
                    waitFor(d);
                } else if (bond == BluetoothDevice.BOND_NONE) {
                    waiting = null;
                    say(getString(R.string.bt_pair_failed, name(d)));
                }
                break;
            default: // A2DP or headset connection
                if (d != null && intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED) {
                    handler.removeCallbacks(gaveUp);
                    waiting = null;
                    say(getString(R.string.bt_connected_spoken, name(d)));
                    scroll.scrollTo(0, 0); // its green card is the first one
                }
                // The cards moved under her finger.
                GuardedRoot.lock(this, Ui.LOCK_AFTER_REBUILD_MS);
        }
        fill();
    }

    private void waitFor(BluetoothDevice d) {
        waiting = d;
        handler.removeCallbacks(gaveUp);
        handler.postDelayed(gaveUp, CONNECT_WAIT_MS);
    }

    private void tap(BluetoothDevice d) {
        if (!allowed() || waiting != null || restarting) return;
        if (connected(d)) {
            say(getString(R.string.bt_already, name(d)));
            return;
        }
        adapter.cancelDiscovery();
        if (d.getBondState() == BluetoothDevice.BOND_BONDED) {
            say(getString(R.string.bt_connecting, name(d)));
            waitFor(d);
            // Not while another one is playing: the restart would cut it off.
            if (!anyConnected()) restarting = adapter.disable();
        } else if (d.createBond()) {
            waiting = d; // BOND_STATE_CHANGED always follows
            say(getString(R.string.bt_pairing, name(d)));
        } else {
            say(getString(R.string.bt_pair_failed, name(d)));
        }
        fill();
    }

    private boolean connected(BluetoothDevice d) {
        for (BluetoothProfile p : profiles.values()) if (p.getConnectedDevices().contains(d)) return true;
        return false;
    }

    private boolean anyConnected() {
        for (BluetoothProfile p : profiles.values()) if (!p.getConnectedDevices().isEmpty()) return true;
        return false;
    }

    /** Headphones, speakers, hands-free kits and car audio; never a watch, a keyboard or someone's phone. */
    private static boolean isAudio(BluetoothDevice d) {
        BluetoothClass c = d.getBluetoothClass();
        return c != null && c.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO;
    }

    private static String name(BluetoothDevice d) {
        String alias = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ? d.getAlias() : null;
        String n = alias != null ? alias : d.getName();
        return n == null ? d.getAddress() : n;
    }

    private void say(String text) {
        status.setText(text);
        VoiceSpeaker.speak(this, text);
    }

    private void fill() {
        List<BluetoothDevice> list = new ArrayList<>();
        if (adapter != null && allowed()) {
            for (BluetoothDevice d : adapter.getBondedDevices()) if (isAudio(d)) list.add(d);
            list.addAll(found.values());
            if (adapter.isDiscovering()) search.setUnavailable(getString(R.string.bt_searching));
            else search.setAvailable();
        }
        cards.removeAllViews();
        for (BluetoothDevice d : list) if (connected(d)) addCard(connectedCard(d));
        boolean anyOn = cards.getChildCount() > 0;
        boolean titled = false;
        for (BluetoothDevice d : list) {
            if (connected(d)) continue;
            if (anyOn && !titled) addCard(Ui.text(this, getString(R.string.bt_others), Ui.Type.CAPTION, R.color.ink_soft));
            titled = true;
            addCard(card(d));
        }
    }

    private void addCard(View v) {
        cards.addView(v, row(LinearLayout.LayoutParams.WRAP_CONTENT, cards.getChildCount() == 0 ? 0 : Ui.gapPx(this)));
    }

    private Key card(BluetoothDevice d) {
        int state = d.equals(waiting) ? R.string.bt_state_wait
                : d.getBondState() == BluetoothDevice.BOND_BONDED ? R.string.bt_state_saved : R.string.bt_state_new;
        Key k = Ui.key(this, Key.Kind.NEUTRAL, Key.Size.SECONDARY_2LINE, icon(d), name(d), getString(state), () -> tap(d));
        k.setLabelSize(26f, 18f);
        return k.soft();
    }

    /** The one in use: a big green card with its icon, its name and a white «✓ CONECTADO». */
    private View connectedCard(BluetoothDevice d) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(this, 14);
        card.setPadding(pad, pad, pad, pad + Ui.dp(this, Ui.LIP_DP));
        ImageView icon = new ImageView(this);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setImageDrawable(Ui.icon(this, icon(d), R.color.on_action, 64));
        card.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64)));

        TextView name = Ui.autoText(this, name(d), Ui.Type.LABEL, R.color.on_action, 1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        card.addView(name, row(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 4)));

        String on = getString(R.string.bt_state_on);
        TextView pill = Ui.text(this, on.toUpperCase(Language.locale()), Ui.Type.CAPTION, R.color.action_go);
        pill.setTypeface(Ui.font(this, Ui.WEIGHT_HEAVY));
        pill.setCompoundDrawables(Ui.icon(this, R.drawable.ic_check, R.color.action_go, 28), null, null, null);
        pill.setCompoundDrawablePadding(Ui.dp(this, 6));
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(pad, Ui.dp(this, 4), pad, Ui.dp(this, 4));
        pill.setBackground(Ui.rounded(this, R.color.on_action, Ui.RADIUS_PILL_DP));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(this, 8);
        card.addView(pill, plp);

        Ui.setDescription(card, name(d) + ", " + on);
        int face = getColor(R.color.action_go);
        int lip = getColor(R.color.action_go_lip);
        Ui.bindPress(card, Ui.keyDrawable(this, face, face, 0f, lip, Ui.RADIUS_KEY_DP, false, false),
                Ui.keyDrawable(this, face, face, 0f, lip, Ui.RADIUS_KEY_DP, true, false), 0f, () -> tap(d));
        return card;
    }

    private static int icon(BluetoothDevice d) {
        BluetoothClass c = d.getBluetoothClass();
        int kind = c == null ? 0 : c.getDeviceClass();
        return kind == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES || kind == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET
                || kind == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE ? R.drawable.ic_headphones : R.drawable.ic_volume_up;
    }
}
