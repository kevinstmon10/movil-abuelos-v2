package org.abueloos.os;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Family panel section «Medicinas»: add, change and remove her daily medicine reminders on the phone
 * itself (a name and a time; the same medicine at two times is two rows). Only while the phone has no
 * family cloud, like LocalContactsPanel. Every change re-arms the alarms.
 */
final class LocalMedicinesPanel {
    private LocalMedicinesPanel() {}

    static void add(FamilyActivity a, LinearLayout col, Runnable rerender) {
        col.addView(FamilyPanelViews.sectionHeader(a, KidMode.text(a, R.string.family_section_medicines, R.string.kid_section_reminders)));
        if (CloudApi.isConfigured(a)) {
            col.addView(FamilyPanelViews.paragraph(a, a.getString(R.string.family_medicines_cloud)));
            return;
        }
        List<AbueloStore.ReminderItem> list = new ArrayList<>(AbueloStore.reminders(a));
        list.sort((x, y) -> x.timeHm.compareTo(y.timeHm));
        col.addView(FamilyPanelViews.paragraph(a, list.isEmpty()
                ? KidMode.text(a, R.string.family_medicines_none, R.string.kid_reminders_none)
                : KidMode.text(a, R.string.family_medicines_hint, R.string.kid_reminders_hint)));
        for (AbueloStore.ReminderItem r : list) {
            addButton(a, col, a.getString(R.string.family_medicine_row, r.timeHm, r.title),
                    () -> actions(a, r, rerender));
        }
        if (list.size() >= FamilyRules.MAX_MEDICINES) {
            col.addView(FamilyPanelViews.paragraph(a, a.getString(KidMode.on(a) ? R.string.kid_reminders_full : R.string.family_medicines_full, FamilyRules.MAX_MEDICINES)));
            return;
        }
        addButton(a, col, KidMode.text(a, R.string.family_medicine_add, R.string.kid_reminder_add), () -> edit(a, null, "", "09:00", rerender));
    }

    private static void addButton(FamilyActivity a, LinearLayout col, CharSequence label, Runnable action) {
        col.addView(FamilyPanelViews.button(a, label, action), FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
    }

    private static void actions(FamilyActivity a, AbueloStore.ReminderItem r, Runnable rerender) {
        if (!a.panelOpen()) return;
        String[] labels = {a.getString(R.string.family_contact_edit), a.getString(R.string.family_contact_delete)};
        a.showTracked(new AlertDialog.Builder(a)
                .setTitle(a.getString(R.string.family_medicine_row, r.timeHm, r.title))
                .setItems(labels, (d, which) -> {
                    if (!a.panelOpen()) return;
                    if (which == 0) edit(a, r.id, r.title, r.timeHm, rerender);
                    else confirmDelete(a, r, rerender);
                })
                .setNegativeButton(R.string.family_cancel, null)
                .create());
    }

    private static void confirmDelete(FamilyActivity a, AbueloStore.ReminderItem r, Runnable rerender) {
        a.showTracked(new AlertDialog.Builder(a)
                .setTitle(a.getString(R.string.family_medicine_delete_confirm, r.title, r.timeHm))
                .setPositiveButton(R.string.family_contact_delete, (d, w) -> {
                    if (!a.panelOpen()) return;
                    AbueloStore.deleteReminder(a, r.id);
                    ReminderScheduler.rescheduleAll(a);
                    rerender.run();
                })
                .setNegativeButton(R.string.family_cancel, null)
                .create());
    }

    /** Name and time; Guardar works only with a valid name. id null = a new reminder. */
    private static void edit(FamilyActivity a, String id, String title, String timeHm, Runnable rerender) {
        if (!a.panelOpen()) return;
        final String[] time = {timeHm};
        EditText titleBox = new EditText(a);
        titleBox.setHint(KidMode.text(a, R.string.family_medicine_name, R.string.kid_reminder_name));
        titleBox.setText(title);
        titleBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        titleBox.setSingleLine(true);
        titleBox.setTypeface(Ui.font(a, Ui.WEIGHT_BOLD));
        titleBox.setMinHeight(Ui.dp(a, Ui.MIN_TOUCH_DP));
        final TextView[] key = new TextView[1];
        key[0] = FamilyPanelViews.button(a, a.getString(R.string.family_medicine_time, time[0]), () -> {
            int mins = ReminderScheduler.parseHmToMinutes(time[0]);
            if (mins < 0) mins = 9 * 60;
            a.showTracked(new TimePickerDialog(a, (picker, h, m) -> {
                String t = FamilyRules.timeHm(h, m);
                if (t == null) return;
                time[0] = t;
                key[0].setText(a.getString(R.string.family_medicine_time, t));
            }, mins / 60, mins % 60, true));
        });
        TextView timeKey = key[0];
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, FamilyPanelViews.PAD_DP);
        box.setPadding(pad, 0, pad, 0);
        box.addView(titleBox);
        box.addView(timeKey, FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle(id == null ? KidMode.text(a, R.string.family_medicine_add, R.string.kid_reminder_add) : a.getString(R.string.family_contact_edit))
                .setView(box)
                .setPositiveButton(R.string.family_contact_save, (d, w) -> {
                    String t = FamilyRules.cleanMedicineTitle(titleBox.getText().toString());
                    if (!a.panelOpen() || t == null) return;
                    if (id == null) {
                        if (AbueloStore.reminders(a).size() >= FamilyRules.MAX_MEDICINES) return;
                        AbueloStore.addReminder(a, time[0], t, false);
                    } else {
                        AbueloStore.updateReminder(a, id, t, time[0]);
                    }
                    ReminderScheduler.rescheduleAll(a);
                    Toast.makeText(a, KidMode.text(a, R.string.family_medicine_saved, R.string.kid_reminder_saved), Toast.LENGTH_SHORT).show();
                    rerender.run();
                })
                .setNegativeButton(R.string.family_cancel, null)
                .create();
        dialog.setOnShowListener(d -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            Runnable check = () -> save.setEnabled(FamilyRules.cleanMedicineTitle(titleBox.getText().toString()) != null);
            check.run();
            titleBox.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) { check.run(); }
            });
        });
        a.showTracked(dialog);
    }
}
