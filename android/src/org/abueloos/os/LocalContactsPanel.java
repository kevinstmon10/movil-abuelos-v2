package org.abueloos.os;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.List;

/**
 * Family panel section «Contactos»: add, change, delete and order her contacts on the phone itself,
 * or bring one from the phone's address book. Only while the phone has no family cloud: with one,
 * the next sync would replace the list, so the family changes it from its app instead.
 */
final class LocalContactsPanel {
    private LocalContactsPanel() {}

    static void add(FamilyActivity a, LinearLayout col, Runnable rerender) {
        col.addView(FamilyPanelViews.sectionHeader(a, a.getString(R.string.family_section_contacts)));
        if (CloudApi.isConfigured(a)) {
            col.addView(FamilyPanelViews.paragraph(a, a.getString(R.string.family_contacts_cloud)));
            return;
        }
        List<AbueloStore.ContactItem> list = AbueloStore.storedContacts(a);
        col.addView(FamilyPanelViews.paragraph(a, a.getString(list.isEmpty()
                ? R.string.family_contacts_none : R.string.family_contacts_faces)));
        for (int i = 0; i < list.size(); i++) {
            AbueloStore.ContactItem it = list.get(i);
            int pos = i;
            addButton(a, col, a.getString(R.string.family_contact_row, i + 1, it.name, it.phone),
                    () -> actions(a, it, pos, list.size(), rerender));
        }
        if (list.size() >= FamilyRules.MAX_CONTACTS) {
            col.addView(FamilyPanelViews.paragraph(a, a.getString(R.string.family_contacts_full, FamilyRules.MAX_CONTACTS)));
            return;
        }
        addButton(a, col, a.getString(R.string.family_contact_add), () -> edit(a, null, "", "", rerender));
        addButton(a, col, a.getString(R.string.family_contact_import), a::pickPhoneContact);
    }

    private static void addButton(FamilyActivity a, LinearLayout col, CharSequence label, Runnable action) {
        col.addView(FamilyPanelViews.button(a, label, action), FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
    }

    /** Cambiar, Subir, Bajar, Borrar for one contact. */
    private static void actions(FamilyActivity a, AbueloStore.ContactItem it, int pos, int count, Runnable rerender) {
        if (!a.panelOpen()) return;
        String[] labels = {
                a.getString(R.string.family_contact_edit),
                a.getString(R.string.family_contact_up),
                a.getString(R.string.family_contact_down),
                a.getString(R.string.family_contact_delete)};
        a.showTracked(new AlertDialog.Builder(a)
                .setTitle(it.name)
                .setItems(labels, (d, which) -> {
                    if (!a.panelOpen()) return;
                    switch (which) {
                        case 0: edit(a, it.id, it.name, it.phone, rerender); return;
                        case 1: if (pos > 0) AbueloStore.moveContact(a, it.id, -1); break;
                        case 2: if (pos < count - 1) AbueloStore.moveContact(a, it.id, 1); break;
                        default: confirmDelete(a, it, rerender); return;
                    }
                    rerender.run();
                })
                .setNegativeButton(R.string.family_cancel, null)
                .create());
    }

    private static void confirmDelete(FamilyActivity a, AbueloStore.ContactItem it, Runnable rerender) {
        a.showTracked(new AlertDialog.Builder(a)
                .setTitle(a.getString(R.string.family_contact_delete_confirm, it.name))
                .setPositiveButton(R.string.family_contact_delete, (d, w) -> {
                    if (!a.panelOpen()) return;
                    AbueloStore.deleteContact(a, it.id);
                    rerender.run();
                })
                .setNegativeButton(R.string.family_cancel, null)
                .create());
    }

    /** Name and number; Guardar works only while both are valid. id null = a new contact. */
    static void edit(FamilyActivity a, String id, String name, String phone, Runnable rerender) {
        if (!a.panelOpen()) return;
        EditText nameBox = field(a, R.string.family_contact_name, name,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText phoneBox = field(a, R.string.family_contact_phone, phone, InputType.TYPE_CLASS_PHONE);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, FamilyPanelViews.PAD_DP);
        box.setPadding(pad, 0, pad, 0);
        box.addView(nameBox);
        box.addView(phoneBox, FamilyPanelViews.params(a, FamilyPanelViews.GAP_DP));
        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle(id == null ? R.string.family_contact_add : R.string.family_contact_edit)
                .setView(box)
                .setPositiveButton(R.string.family_contact_save, (d, w) -> {
                    String n = FamilyRules.cleanContactName(nameBox.getText().toString());
                    String p = FamilyRules.cleanContactPhone(phoneBox.getText().toString());
                    if (!a.panelOpen() || n == null || p == null) return;
                    if (id == null) {
                        if (AbueloStore.storedContacts(a).size() >= FamilyRules.MAX_CONTACTS) return;
                        AbueloStore.addOrUpdateContact(a, n, p, a.getString(R.string.group_family));
                    } else {
                        AbueloStore.updateContact(a, id, n, p);
                    }
                    Toast.makeText(a, R.string.family_contact_saved, Toast.LENGTH_SHORT).show();
                    rerender.run();
                })
                .setNegativeButton(R.string.family_cancel, null)
                .create();
        dialog.setOnShowListener(d -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            Runnable check = () -> save.setEnabled(
                    FamilyRules.cleanContactName(nameBox.getText().toString()) != null
                            && FamilyRules.cleanContactPhone(phoneBox.getText().toString()) != null);
            check.run();
            TextWatcher watcher = new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) { check.run(); }
            };
            nameBox.addTextChangedListener(watcher);
            phoneBox.addTextChangedListener(watcher);
        });
        a.showTracked(dialog);
    }

    private static EditText field(FamilyActivity a, int hintRes, String value, int inputType) {
        EditText e = new EditText(a);
        e.setHint(hintRes);
        e.setText(value);
        e.setInputType(inputType);
        e.setSingleLine(true);
        e.setTypeface(Ui.font(a, Ui.WEIGHT_BOLD));
        e.setMinHeight(Ui.dp(a, Ui.MIN_TOUCH_DP));
        return e;
    }
}
