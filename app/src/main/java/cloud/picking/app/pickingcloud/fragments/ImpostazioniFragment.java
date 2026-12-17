package cloud.picking.app.pickingcloud.fragments;

import android.os.Bundle;
import android.preference.EditTextPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.text.method.DigitsKeyListener;

import cloud.picking.app.pickingcloud.BuildConfig;
import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.helper.AppUpdater;
import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.Utils;

public class ImpostazioniFragment extends PreferenceFragment {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getPreferenceManager().setSharedPreferencesName(
                new SharedPref(getActivity().getApplicationContext()).getAuthSharedPreferencesName());
        addPreferencesFromResource(R.xml.impostazioni);

        Preference maxWeightPref = findPreference(SharedPref.MAX_PESO_COLLO_WARNING);
        if (maxWeightPref instanceof EditTextPreference) {
            final EditTextPreference weightPref = (EditTextPreference) maxWeightPref;
            if (weightPref.getEditText() != null) {
                weightPref.getEditText().setKeyListener(DigitsKeyListener.getInstance("0123456789.,"));
            }
            updateMaxWeightSummary(weightPref, weightPref.getText());
            weightPref.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    String raw = newValue != null ? newValue.toString().trim().replace(',', '.') : "";
                    if (raw.isEmpty()) {
                        updateMaxWeightSummary(weightPref, "");
                        return true;
                    }
                    if (!Utils.isFloat(raw)) {
                        Utils.showToast(getActivity(), "Inserisci un peso numerico valido in kg");
                        return false;
                    }
                    float val = Utils.floatRound(Float.parseFloat(raw), 3);
                    if (val < 0.0f) {
                        Utils.showToast(getActivity(), "Il peso non può essere negativo");
                        return false;
                    }
                    String formatted = val == 0.0f ? "0" : Utils.formatQuantity(val);
                    weightPref.setText(formatted);
                    updateMaxWeightSummary(weightPref, formatted);
                    return false;
                }
            });
        }

        Preference unsavedQtyPref = findPreference(SharedPref.UNSAVED_QTY_ACTION);
        if (unsavedQtyPref instanceof ListPreference) {
            final ListPreference listPref = (ListPreference) unsavedQtyPref;
            updateUnsavedQtySummary(listPref, listPref.getValue());
            listPref.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    updateUnsavedQtySummary(listPref, newValue != null ? newValue.toString() : SharedPref.UNSAVED_QTY_ASK);
                    return true;
                }
            });
        }

        Preference checkUpdatesPref = findPreference("check_updates");
        if (checkUpdatesPref != null) {
            checkUpdatesPref.setSummary("Versione installata: " + BuildConfig.VERSION_NAME
                    + " (build " + BuildConfig.VERSION_CODE + ") — Tocca per controllare");
            checkUpdatesPref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    AppUpdater.checkForUpdate(getActivity(), true);
                    return true;
                }
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        AppUpdater.resumePendingInstallIfPermitted(getActivity());
    }

    private void updateUnsavedQtySummary(ListPreference pref, String value) {
        if (SharedPref.UNSAVED_QTY_SAVE.equals(value)) {
            pref.setSummary("Salva automaticamente la quantità temporanea prima di cambiare prodotto o uscire");
        } else if (SharedPref.UNSAVED_QTY_DISCARD.equals(value)) {
            pref.setSummary("Scarta la quantità temporanea senza chiedere conferma");
        } else {
            pref.setSummary("Chiedi conferma prima di cambiare prodotto o uscire se c'è una quantità non salvata");
        }
    }

    private void updateMaxWeightSummary(EditTextPreference pref, String rawValue) {
        String clean = rawValue != null ? rawValue.trim().replace(',', '.') : "";
        if (!clean.isEmpty() && Utils.isFloat(clean)) {
            float val = Utils.floatRound(Float.parseFloat(clean), 3);
            if (val > 0.0f) {
                pref.setSummary("Chiedi conferma se il peso supera "
                        + Utils.formatQuantity(val) + " kg (0 o vuoto per disattivare)");
                return;
            }
        }
        pref.setSummary("Controllo disattivato (inserisci una soglia in kg per attivarlo)");
    }
}
