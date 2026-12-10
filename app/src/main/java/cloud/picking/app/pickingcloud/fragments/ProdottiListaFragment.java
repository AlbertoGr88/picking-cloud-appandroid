package cloud.picking.app.pickingcloud.fragments;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.AsyncTask;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.support.v7.widget.LinearLayoutManager;
import android.support.v7.widget.RecyclerView;
import android.support.v7.widget.helper.ItemTouchHelper;
import android.text.Editable;
import android.text.Html;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.activity.ListeActivity;
import cloud.picking.app.pickingcloud.adapter.ProdottiListaAdapter;
import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.Utils;
import cloud.picking.app.pickingcloud.model.Lista;
import cloud.picking.app.pickingcloud.model.Prodotto;

public class ProdottiListaFragment extends Fragment {
    public static final String KEY_LISTA = "KEY_LISTA";
    public static String TAG = "ProdottiLista";
    private static final float HIGH_QTY_CONFIRM_THRESHOLD = 999.0f;
    private static final int EAN_MIN_DIGITS_BLOCK = 6;

    private ProdottiListaAdapter adapter;
    private Context c;
    private Switch completaSwitch;
    private boolean completata;
    private String descrizione;
    private String lastUbicazione = "";
    private ImageView eanClearButton;
    private EditText eanProdotto;
    private View eanProdottoContainer;
    private View quickScanBar;
    private Switch quickScanSwitch;
    private View gestureHint;
    private TextView emptyView;
    private boolean quickScanEnabled = false;
    private boolean isSearchTextPasted = false;
    private String key;
    private JSONObject lista;
    private Lista listaModel;
    private ListeActivity listeActivity;
    private String prodottoId = "0";
    private Prodotto prodottoModel;
    private RecyclerView recyclerView;
    private SharedPref sharedPref;

    private class AggiungiProdottoLista extends AsyncTask<String, Void, Boolean> {
        private String toastOnSuccess;
        private boolean scrollToTop = false;

        private AggiungiProdottoLista(String toastOnSuccess) {
            this.toastOnSuccess = toastOnSuccess;
        }

        @Override
        protected void onPreExecute() {
            super.onPreExecute();
            ProdottiListaFragment.this.listeActivity.showProgress(true);
        }

        @Override
        protected Boolean doInBackground(String... params) {
            boolean isEditMode = params[2].equals("1");
            this.scrollToTop = !isEditMode;
            boolean saved = ProdottiListaFragment.this.listaModel.aggiungiProdotto(
                    ProdottiListaFragment.this.key,
                    params[0],
                    params[1],
                    ProdottiListaFragment.this.descrizione,
                    isEditMode,
                    ProdottiListaFragment.this.prodottoId);
            if (saved) {
                ProdottiListaFragment.this.lista = ProdottiListaFragment.this.listaModel.getByKey(ProdottiListaFragment.this.key);
                ProdottiListaFragment.this.listeActivity.setListe(ProdottiListaFragment.this.listaModel.getComplete());
                return true;
            }
            return false;
        }

        @Override
        protected void onPostExecute(Boolean result) {
            super.onPostExecute(result);
            if (!Boolean.TRUE.equals(result)) {
                Utils.showToast(ProdottiListaFragment.this.c, "Errore durante l'aggiunta del prodotto");
            } else if (this.toastOnSuccess != null && !this.toastOnSuccess.isEmpty()) {
                Utils.showToast(ProdottiListaFragment.this.c, this.toastOnSuccess);
            }
            ProdottiListaFragment.this.refreshListUi();
            if (Boolean.TRUE.equals(result) && this.scrollToTop && ProdottiListaFragment.this.recyclerView != null) {
                ProdottiListaFragment.this.recyclerView.scrollToPosition(0);
            }
            ProdottiListaFragment.this.focusScanBox();
            ProdottiListaFragment.this.listeActivity.showProgress(false);
        }
    }

    private class CambiaStatoLista extends AsyncTask<Boolean, Void, Boolean> {
        private boolean targetCompleta;

        private CambiaStatoLista() {
        }

        @Override
        protected void onPreExecute() {
            super.onPreExecute();
            ProdottiListaFragment.this.listeActivity.showProgress(true);
        }

        @Override
        protected Boolean doInBackground(Boolean... params) {
            this.targetCompleta = params[0];
            boolean ok = ProdottiListaFragment.this.listaModel.cambiaStato(ProdottiListaFragment.this.key, this.targetCompleta);
            if (ok) {
                ProdottiListaFragment.this.completata = this.targetCompleta;
                ProdottiListaFragment.this.lista = ProdottiListaFragment.this.listaModel.getByKey(ProdottiListaFragment.this.key);
                ProdottiListaFragment.this.listeActivity.setListe(ProdottiListaFragment.this.listaModel.getComplete());
            }
            return ok;
        }

        @Override
        protected void onPostExecute(Boolean result) {
            super.onPostExecute(result);
            if (!Boolean.TRUE.equals(result)) {
                Utils.showToast(ProdottiListaFragment.this.c, "Errore durante il cambio stato della lista");
                ProdottiListaFragment.this.syncCompletaSwitch();
            } else {
                ProdottiListaFragment.this.setListaCompleta(this.targetCompleta);
                ProdottiListaFragment.this.focusScanBox();
            }
            ProdottiListaFragment.this.listeActivity.showProgress(false);
        }
    }

    private class CancellaProdottoLista extends AsyncTask<String, Void, Boolean> {
        private CancellaProdottoLista() {
        }

        @Override
        protected void onPreExecute() {
            super.onPreExecute();
            ProdottiListaFragment.this.listeActivity.showProgress(true);
        }

        @Override
        protected Boolean doInBackground(String... params) {
            boolean deleted = ProdottiListaFragment.this.listaModel.cancellaProdottoPerPosizione(
                    ProdottiListaFragment.this.key, params[0]);
            if (deleted) {
                ProdottiListaFragment.this.lista = ProdottiListaFragment.this.listaModel.getByKey(ProdottiListaFragment.this.key);
                ProdottiListaFragment.this.listeActivity.setListe(ProdottiListaFragment.this.listaModel.getComplete());
                return true;
            }
            return false;
        }

        @Override
        protected void onPostExecute(Boolean result) {
            super.onPostExecute(result);
            if (!Boolean.TRUE.equals(result)) {
                Utils.showToast(ProdottiListaFragment.this.c, "Errore durante l'eliminazione del prodotto");
            }
            ProdottiListaFragment.this.refreshListUi();
            ProdottiListaFragment.this.focusScanBox();
            ProdottiListaFragment.this.listeActivity.showProgress(false);
        }
    }

    private class CaricaLista extends AsyncTask<Void, Void, JSONObject> {
        private CaricaLista() {
        }

        @Override
        protected void onPreExecute() {
            super.onPreExecute();
            ProdottiListaFragment.this.listeActivity.showProgress(true);
        }

        @Override
        protected JSONObject doInBackground(Void... voids) {
            ProdottiListaFragment.this.lista = ProdottiListaFragment.this.listaModel.getByKey(ProdottiListaFragment.this.key);
            // Pre-carica e indicizza l'anagrafica prodotti una sola volta all'apertura della lista
            ProdottiListaFragment.this.prodottoModel.load();
            return ProdottiListaFragment.this.lista;
        }

        @Override
        protected void onPostExecute(JSONObject result) {
            super.onPostExecute(result);
            if (ProdottiListaFragment.this.lista == null) {
                Utils.showToast(ProdottiListaFragment.this.c, "Lista non trovata");
                ProdottiListaFragment.this.listeActivity.showProgress(false);
                if (getFragmentManager() != null) {
                    getFragmentManager().popBackStack();
                }
                return;
            }
            ProdottiListaFragment.this.completata = ProdottiListaFragment.this.lista
                    .optString("completata", ProdottiListaFragment.this.lista.optString("completa", "0"))
                    .equals("1");
            JSONArray prodotti = ProdottiListaFragment.this.lista.optJSONArray("prodotti");
            ProdottiListaFragment.this.adapter = new ProdottiListaAdapter(
                    prodotti != null ? prodotti : new JSONArray(), null);
            ProdottiListaFragment.this.recyclerView.setAdapter(ProdottiListaFragment.this.adapter);
            ProdottiListaFragment.this.setListaCompleta(ProdottiListaFragment.this.completata);
            ProdottiListaFragment.this.syncCompletaSwitch();
            ProdottiListaFragment.this.refreshListUi();
            ProdottiListaFragment.this.listeActivity.invalidateOptionsMenu();
            ProdottiListaFragment.this.focusScanBox();
            ProdottiListaFragment.this.listeActivity.showProgress(false);
        }
    }

    private class CercaProdotto extends AsyncTask<String, Void, JSONObject> {
        private String barcode;

        private CercaProdotto() {
        }

        @Override
        protected void onPreExecute() {
            super.onPreExecute();
            ProdottiListaFragment.this.listeActivity.showProgress(true);
        }

        @Override
        protected JSONObject doInBackground(String... params) {
            this.barcode = Utils.sanitizeBarcode(params[0]);
            if (this.barcode.isEmpty()) {
                return null;
            }
            ProdottiListaFragment.this.prodottoModel.load();
            return ProdottiListaFragment.this.prodottoModel.getProdottoByEAN(this.barcode);
        }

        @Override
        protected void onPostExecute(JSONObject prod) {
            super.onPostExecute(prod);
            ProdottiListaFragment.this.listeActivity.showProgress(false);
            ProdottiListaFragment.this.handleBarcodeLookupResult(this.barcode, prod);
        }
    }

    private void handleBarcodeLookupResult(String barcode, JSONObject prod) {
        if (prod != null) {
            this.prodottoId = prod.optString("pid", "");
            this.descrizione = prod.optString("pde", "");
            this.lastUbicazione = prod.optString("pub", "").trim();
        } else {
            this.prodottoId = "0";
            this.descrizione = "";
            this.lastUbicazione = "";
            Utils.playErrorTone();
        }

        if (this.quickScanEnabled) {
            String label = !this.descrizione.isEmpty() ? this.descrizione : barcode;
            new AggiungiProdottoLista("+1 aggiunto: " + label).execute(barcode, "1", "0");
        } else {
            showQuantityModal(barcode, null, false, this.lastUbicazione);
        }
    }

    private void focusScanBox() {
        if (this.eanProdotto == null) {
            return;
        }
        this.eanProdotto.getText().clear();
        if (this.completata) {
            return;
        }
        this.eanProdotto.requestFocus();
        this.eanProdotto.post(new Runnable() {
            @Override
            public void run() {
                if (ProdottiListaFragment.this.eanProdotto != null && !ProdottiListaFragment.this.completata) {
                    ProdottiListaFragment.this.eanProdotto.requestFocus();
                    Utils.hideSoftKeyboard(ProdottiListaFragment.this.eanProdotto);
                }
            }
        });
    }

    private void refreshListUi() {
        JSONArray prodotti = this.lista != null ? this.lista.optJSONArray("prodotti") : new JSONArray();
        if (prodotti == null) {
            prodotti = new JSONArray();
        }
        if (this.adapter != null) {
            this.adapter.setData(prodotti);
        }
        int count = prodotti.length();
        float totalPieces = 0.0f;
        for (int i = 0; i < count; i++) {
            JSONObject item = prodotti.optJSONObject(i);
            if (item != null) {
                String rawQ = item.optString("quantita", "0").replace(',', '.');
                if (Utils.isFloat(rawQ)) {
                    totalPieces = Utils.floatRound(totalPieces + Float.parseFloat(rawQ), 3);
                }
            }
        }
        if (this.emptyView != null) {
            this.emptyView.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        }
        if (this.listeActivity != null && this.listeActivity.getSupportActionBar() != null && this.lista != null) {
            this.listeActivity.getSupportActionBar().setTitle(this.lista.optString("nome", ""));
            String artLbl = count == 1 ? "1 articolo" : (count + " articoli");
            this.listeActivity.getSupportActionBar().setSubtitle(
                    artLbl + " · " + Utils.formatQuantity(totalPieces) + " pz totali");
        }
    }

    private float getExistingQuantityInList(String barcode) {
        if (this.lista == null || barcode == null || barcode.isEmpty()) {
            return 0.0f;
        }
        JSONArray prodotti = this.lista.optJSONArray("prodotti");
        if (prodotti == null) {
            return 0.0f;
        }
        for (int i = 0; i < prodotti.length(); i++) {
            JSONObject item = prodotti.optJSONObject(i);
            if (item != null && barcode.equals(item.optString("id", item.optString("barcode", "")))) {
                String rawQ = item.optString("quantita", "0").replace(',', '.');
                return Utils.isFloat(rawQ) ? Utils.floatRound(Float.parseFloat(rawQ), 3) : 0.0f;
            }
        }
        return 0.0f;
    }

    private boolean isSearchTextPasted() {
        return this.isSearchTextPasted;
    }

    private void isSearchTextPasted(boolean value) {
        this.isSearchTextPasted = value;
    }

    private void search(String query) {
        String sanitized = Utils.sanitizeBarcode(query);
        this.eanProdotto.getText().clear();
        if (!sanitized.isEmpty() && !this.completata) {
            if (this.prodottoModel.isLoaded()) {
                JSONObject prod = this.prodottoModel.getProdottoByEAN(sanitized);
                handleBarcodeLookupResult(sanitized, prod);
            } else {
                new CercaProdotto().execute(sanitized);
            }
        }
    }

    private void promptDeleteItem(final JSONObject item) {
        if (item == null) {
            return;
        }
        final String itemId = item.optString("id", item.optString("barcode", ""));
        String desc = item.optString("descrizione", "").trim();
        String display = !desc.isEmpty() ? (desc + " (" + itemId + ")") : itemId;
        new AlertDialog.Builder(this.c)
                .setTitle(R.string.conferma)
                .setMessage(Html.fromHtml(getString(
                        R.string.conferma_cancella_prodotto_lista_messaggio,
                        "<b>" + display + "</b>")))
                .setNegativeButton(android.R.string.no, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        ProdottiListaFragment.this.focusScanBox();
                    }
                })
                .setPositiveButton(android.R.string.yes, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        new CancellaProdottoLista().execute(itemId);
                    }
                })
                .create()
                .show();
    }

    private void setListaCompleta(boolean isCompleta) {
        if (this.adapter == null) {
            return;
        }
        if (isCompleta) {
            this.eanProdottoContainer.setVisibility(View.GONE);
            this.adapter.setListener(new ProdottiListaAdapter.ListListener() {
                @Override
                public void onSingleClick(JSONObject item, int position) {
                    Utils.showToast(ProdottiListaFragment.this.c, "Lista completata: riaprila per modificare");
                }

                @Override
                public void onLongClick(JSONObject item, int position) {
                    Utils.showToast(ProdottiListaFragment.this.c, "Lista completata: riaprila per modificare");
                }
            });
            return;
        }
        this.eanProdottoContainer.setVisibility(View.VISIBLE);
        this.adapter.setListener(new ProdottiListaAdapter.ListListener() {
            @Override
            public void onSingleClick(JSONObject item, int position) {
                Utils.showToast(ProdottiListaFragment.this.c, "Tieni premuto per modificare · Scorri a sinistra per eliminare");
            }

            @Override
            public void onLongClick(JSONObject item, int position) {
                if (item == null) {
                    return;
                }
                ProdottiListaFragment.this.prodottoId = item.optString("prodotto_id", "0");
                ProdottiListaFragment.this.descrizione = item.optString("descrizione", "");
                String barcode = item.optString("id", item.optString("barcode", ""));
                ProdottiListaFragment.this.showQuantityModal(
                        barcode,
                        item.optString("quantita", ""),
                        true,
                        "");
            }
        });
    }

    private void syncCompletaSwitch() {
        if (this.completaSwitch == null) {
            return;
        }
        this.completaSwitch.setOnCheckedChangeListener(null);
        this.completaSwitch.setChecked(this.completata);
        this.completaSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                new CambiaStatoLista().execute(isChecked);
            }
        });
    }

    private void applyRoundedBg(View view, int fillColor, int strokeColor, float radiusDp) {
        if (view == null || this.c == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fillColor);
        bg.setCornerRadius(density * radiusDp);
        if (strokeColor != 0) {
            bg.setStroke(Math.max(1, (int) density), strokeColor);
        }
        view.setBackground(bg);
    }

    private boolean isLikelyEanInput(String raw, String currentBarcode) {
        if (raw == null) {
            return false;
        }
        String clean = raw.trim();
        if (clean.isEmpty()) {
            return false;
        }
        if (currentBarcode != null && !currentBarcode.isEmpty() && clean.equalsIgnoreCase(currentBarcode)) {
            return true;
        }
        String digitsOnly = clean.replace(",", "").replace(".", "");
        if (digitsOnly.matches("\\d+") && !clean.contains(".") && !clean.contains(",") && clean.length() >= EAN_MIN_DIGITS_BLOCK) {
            return true;
        }
        return false;
    }

    private void showQuantityModal(final String barcode, final String currentQty, final boolean isEdit, final String ubicazione) {
        LayoutInflater inflater = LayoutInflater.from(this.c);
        View modalView = inflater.inflate(R.layout.dialog_lista_quantita, null);

        TextView modeBadge = (TextView) modalView.findViewById(R.id.modal_qty_mode_badge);
        TextView ubiBadge = (TextView) modalView.findViewById(R.id.modal_qty_ubi_badge);
        TextView titleView = (TextView) modalView.findViewById(R.id.modal_qty_title);
        TextView subtitleView = (TextView) modalView.findViewById(R.id.modal_qty_subtitle);
        TextView unknownWarn = (TextView) modalView.findViewById(R.id.modal_qty_unknown_warn);
        final TextView eanAlert = (TextView) modalView.findViewById(R.id.modal_qty_ean_alert);
        final TextView highAlert = (TextView) modalView.findViewById(R.id.modal_qty_high_alert);

        Button btnMinus = (Button) modalView.findViewById(R.id.modal_qty_minus);
        final EditText input = (EditText) modalView.findViewById(R.id.modal_qty_input);
        Button btnPlus = (Button) modalView.findViewById(R.id.modal_qty_plus);
        Button btnAdd5 = (Button) modalView.findViewById(R.id.modal_qty_add5);
        Button btnAdd10 = (Button) modalView.findViewById(R.id.modal_qty_add10);
        Button btnAdd20 = (Button) modalView.findViewById(R.id.modal_qty_add20);
        Button btnReset = (Button) modalView.findViewById(R.id.modal_qty_reset);
        Button btnCancel = (Button) modalView.findViewById(R.id.modal_qty_cancel);
        final Button btnSave = (Button) modalView.findViewById(R.id.modal_qty_save);

        // Styling coerente con l'anteprima
        applyRoundedBg(modeBadge, Color.parseColor("#33FFFFFF"), 0, 10f);
        applyRoundedBg(ubiBadge, Color.parseColor("#44000000"), 0, 6f);
        applyRoundedBg(unknownWarn, Color.parseColor("#FFFBEB"), Color.parseColor("#FCD34D"), 8f);
        applyRoundedBg(eanAlert, Color.parseColor("#FEF2F2"), Color.parseColor("#FCA5A5"), 8f);
        applyRoundedBg(highAlert, Color.parseColor("#FFFBEB"), Color.parseColor("#FCD34D"), 8f);
        applyRoundedBg(btnMinus, Color.parseColor("#FFE4E6"), Color.parseColor("#FECDD3"), 10f);
        applyRoundedBg(btnPlus, Color.parseColor("#D1FAE5"), Color.parseColor("#A7F3D0"), 10f);
        applyRoundedBg(input, Color.parseColor("#F8FAFC"), Color.parseColor("#CBD5E1"), 10f);
        applyRoundedBg(btnAdd5, Color.parseColor("#F1F5F9"), Color.parseColor("#E2E8F0"), 8f);
        applyRoundedBg(btnAdd10, Color.parseColor("#F1F5F9"), Color.parseColor("#E2E8F0"), 8f);
        applyRoundedBg(btnAdd20, Color.parseColor("#F1F5F9"), Color.parseColor("#E2E8F0"), 8f);
        applyRoundedBg(btnReset, Color.parseColor("#F1F5F9"), Color.parseColor("#E2E8F0"), 8f);
        applyRoundedBg(btnCancel, Color.parseColor("#F1F5F9"), Color.parseColor("#E2E8F0"), 10f);
        applyRoundedBg(btnSave, Color.parseColor("#00647b"), 0, 10f);

        modeBadge.setText(isEdit ? "MODIFICA TOTALE" : "AGGIUNGI QUANTITÀ");
        if (ubicazione != null && !ubicazione.isEmpty()) {
            ubiBadge.setText("UBI: " + ubicazione);
            ubiBadge.setVisibility(View.VISIBLE);
        } else {
            ubiBadge.setVisibility(View.GONE);
        }

        boolean isUnknown = this.descrizione == null || this.descrizione.trim().isEmpty();
        titleView.setText(!isUnknown ? this.descrizione.trim() : ("Codice " + barcode));
        unknownWarn.setVisibility(isUnknown ? View.VISIBLE : View.GONE);

        float existingQty = getExistingQuantityInList(barcode);
        String sub = "EAN: " + barcode;
        if (!isEdit && existingQty > 0.0f) {
            sub += " · Già in lista: " + Utils.formatQuantity(existingQty) + " pz";
        }
        subtitleView.setText(sub);

        float initialVal = 1.0f;
        if (isEdit && currentQty != null && !currentQty.isEmpty()) {
            String cleanQty = currentQty.replace(',', '.');
            if (Utils.isFloat(cleanQty)) {
                initialVal = Utils.floatRound(Float.parseFloat(cleanQty), 3);
            }
        }
        final float[] lastValidQty = new float[]{initialVal};
        final boolean[] isInternalUpdate = new boolean[]{false};

        final Runnable updateModalUi = new Runnable() {
            @Override
            public void run() {
                String formatted = Utils.formatQuantity(lastValidQty[0]);
                btnSave.setText(isEdit ? ("Aggiorna (" + formatted + ")") : ("Salva (+" + formatted + ")"));
                highAlert.setVisibility(lastValidQty[0] > HIGH_QTY_CONFIRM_THRESHOLD ? View.VISIBLE : View.GONE);
            }
        };

        final Runnable applyValidQtyToInput = new Runnable() {
            @Override
            public void run() {
                isInternalUpdate[0] = true;
                try {
                    String formatted = Utils.formatQuantity(lastValidQty[0]);
                    input.setText(formatted);
                    input.setSelection(formatted.length());
                } finally {
                    isInternalUpdate[0] = false;
                }
                updateModalUi.run();
            }
        };

        applyValidQtyToInput.run();

        final AlertDialog dialog = new AlertDialog.Builder(this.c)
                .setView(modalView)
                .setCancelable(true)
                .create();

        dialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface d) {
                ProdottiListaFragment.this.focusScanBox();
            }
        });

        // Timestamp ultimo blocco EAN per ignorare l'Invio finale automatico dello scanner hardware
        final long[] lastEanBlockTimeMs = new long[]{0L};

        // Funzione di blocco anti-EAN
        final Runnable triggerEanBlock = new Runnable() {
            @Override
            public void run() {
                lastEanBlockTimeMs[0] = System.currentTimeMillis();
                eanAlert.setVisibility(View.VISIBLE);
                Utils.playErrorTone();
                if (ProdottiListaFragment.this.sharedPref.isSoundOnError()) {
                    Utils.playErrorSound(ProdottiListaFragment.this.c, R.raw.error);
                }
                applyValidQtyToInput.run();
            }
        };

        // 1° livello: tasti trigger scanner (229/287) -> blocca; tasto Invio fisico/numerico -> salva (salvo Enter finale di uno scan appena bloccato)
        input.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (keyCode == Utils.KEYCODE_SCAN_HSCAN || keyCode == Utils.KEYCODE_SCAN_TRIGGER) {
                    if (event != null && event.getAction() == KeyEvent.ACTION_DOWN) {
                        triggerEanBlock.run();
                    }
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    if (event != null && event.getAction() == KeyEvent.ACTION_UP) {
                        if (System.currentTimeMillis() - lastEanBlockTimeMs[0] < 600L) {
                            return true;
                        }
                        btnSave.performClick();
                    }
                    return true;
                }
                return false;
            }
        });
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                        || actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO
                        || actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                    if (System.currentTimeMillis() - lastEanBlockTimeMs[0] < 600L) {
                        return true;
                    }
                    btnSave.performClick();
                    return true;
                }
                return false;
            }
        });

        // 2° livello Anti-EAN: intercetta incolla/burst da scanner o cifre >= 6 (EAN-8 / EAN-13)
        final boolean[] burstDetected = new boolean[]{false};
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!isInternalUpdate[0] && count > 2) {
                    burstDetected[0] = true;
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (isInternalUpdate[0]) {
                    return;
                }
                String raw = s.toString().trim().replace(',', '.');
                if (burstDetected[0] || ProdottiListaFragment.this.isLikelyEanInput(raw, barcode)) {
                    burstDetected[0] = false;
                    triggerEanBlock.run();
                    return;
                }
                eanAlert.setVisibility(View.GONE);
                if (raw.isEmpty() || ".".equals(raw)) {
                    lastValidQty[0] = 0.0f;
                    updateModalUi.run();
                    return;
                }
                if (Utils.isFloat(raw)) {
                    float parsed = Utils.floatRound(Float.parseFloat(raw), 3);
                    if (parsed >= 0.0f) {
                        lastValidQty[0] = parsed;
                        updateModalUi.run();
                    }
                }
            }
        });

        // Stepper e pulsanti rapidi
        btnMinus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eanAlert.setVisibility(View.GONE);
                lastValidQty[0] = Utils.floatRound(Math.max(0.0f, lastValidQty[0] - 1.0f), 3);
                applyValidQtyToInput.run();
            }
        });
        btnPlus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eanAlert.setVisibility(View.GONE);
                lastValidQty[0] = Utils.floatRound(lastValidQty[0] + 1.0f, 3);
                applyValidQtyToInput.run();
            }
        });
        btnAdd5.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eanAlert.setVisibility(View.GONE);
                lastValidQty[0] = Utils.floatRound(lastValidQty[0] + 5.0f, 3);
                applyValidQtyToInput.run();
            }
        });
        btnAdd10.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eanAlert.setVisibility(View.GONE);
                lastValidQty[0] = Utils.floatRound(lastValidQty[0] + 10.0f, 3);
                applyValidQtyToInput.run();
            }
        });
        btnAdd20.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eanAlert.setVisibility(View.GONE);
                lastValidQty[0] = Utils.floatRound(lastValidQty[0] + 20.0f, 3);
                applyValidQtyToInput.run();
            }
        });
        btnReset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                eanAlert.setVisibility(View.GONE);
                lastValidQty[0] = 0.0f;
                applyValidQtyToInput.run();
            }
        });

        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Utils.hideSoftKeyboard(input);
                dialog.dismiss();
                ProdottiListaFragment.this.focusScanBox();
            }
        });

        // 3° livello Anti-EAN + soglia conferma quantità elevata al Salva
        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String val = input.getText().toString().trim().replace(',', '.');
                if (val.isEmpty()) {
                    Utils.showToast(ProdottiListaFragment.this.c, R.string.inserisci_quantita);
                    Utils.playErrorTone();
                    return;
                }
                if (ProdottiListaFragment.this.isLikelyEanInput(val, barcode)) {
                    triggerEanBlock.run();
                    return;
                }
                if (!Utils.isFloat(val) || Float.parseFloat(val) <= 0.0f) {
                    Utils.showToast(ProdottiListaFragment.this.c, R.string.quantita_non_valida);
                    Utils.playErrorTone();
                    return;
                }
                final float parsed = Utils.floatRound(Float.parseFloat(val), 3);
                if (parsed >= 100000.0f) {
                    triggerEanBlock.run();
                    return;
                }
                if (parsed > HIGH_QTY_CONFIRM_THRESHOLD) {
                    Utils.playErrorTone();
                    new AlertDialog.Builder(ProdottiListaFragment.this.c)
                            .setTitle("Conferma quantità elevata")
                            .setMessage("Hai inserito " + Utils.formatQuantity(parsed) + " pz.\nSei sicuro che la quantità sia corretta?")
                            .setNegativeButton("NO, MODIFICA", null)
                            .setPositiveButton("SÌ, SALVA", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d2, int which) {
                                    Utils.hideSoftKeyboard(input);
                                    dialog.dismiss();
                                    new AggiungiProdottoLista(null).execute(barcode, String.valueOf(parsed), isEdit ? "1" : "0");
                                }
                            })
                            .create()
                            .show();
                    return;
                }
                Utils.hideSoftKeyboard(input);
                dialog.dismiss();
                new AggiungiProdottoLista(null).execute(barcode, String.valueOf(parsed), isEdit ? "1" : "0");
            }
        });

        dialog.show();
    }

    private void attachSwipeToDelete() {
        final Paint redPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        redPaint.setColor(Color.parseColor("#DC2626"));
        final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setFakeBoldText(true);
        final float density = getResources().getDisplayMetrics().density;
        textPaint.setTextSize(density * 13f);
        textPaint.setTextAlign(Paint.Align.RIGHT);

        ItemTouchHelper.SimpleCallback swipeCallback = new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
            @Override
            public int getSwipeDirs(RecyclerView rv, RecyclerView.ViewHolder viewHolder) {
                if (ProdottiListaFragment.this.completata) {
                    return 0;
                }
                return super.getSwipeDirs(rv, viewHolder);
            }

            @Override
            public float getSwipeThreshold(RecyclerView.ViewHolder viewHolder) {
                return 0.5f;
            }

            @Override
            public float getSwipeEscapeVelocity(float defaultValue) {
                return Float.MAX_VALUE;
            }

            @Override
            public boolean onMove(RecyclerView rv, RecyclerView.ViewHolder viewHolder, RecyclerView.ViewHolder target) {
                return false;
            }

            @Override
            public void onSwiped(RecyclerView.ViewHolder viewHolder, int direction) {
                int pos = viewHolder.getAdapterPosition();
                if (ProdottiListaFragment.this.adapter == null || pos == RecyclerView.NO_POSITION) {
                    return;
                }
                JSONObject swipedItem = ProdottiListaFragment.this.adapter.getItemAt(pos);
                // Ripristina visivamente la riga finché l'utente non conferma l'eliminazione
                ProdottiListaFragment.this.adapter.notifyItemChanged(pos);
                if (swipedItem != null) {
                    ProdottiListaFragment.this.promptDeleteItem(swipedItem);
                }
            }

            @Override
            public void onChildDraw(Canvas c, RecyclerView rv, RecyclerView.ViewHolder viewHolder,
                                    float dX, float dY, int actionState, boolean isCurrentlyActive) {
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX < 0) {
                    View itemView = viewHolder.itemView;
                    boolean passedThreshold = Math.abs(dX) >= (itemView.getWidth() * 0.5f);
                    redPaint.setColor(passedThreshold ? Color.parseColor("#B91C1C") : Color.parseColor("#EF4444"));
                    float bottomPad = density * 8f;
                    RectF bgRect = new RectF(
                            itemView.getRight() + dX,
                            itemView.getTop(),
                            itemView.getRight(),
                            itemView.getBottom() - bottomPad);
                    c.drawRoundRect(bgRect, density * 10f, density * 10f, redPaint);
                    if (Math.abs(dX) > density * 64f) {
                        float textY = bgRect.centerY() - ((textPaint.descent() + textPaint.ascent()) / 2.0f);
                        String label = passedThreshold ? "Rilascia per eliminare" : "← Elimina";
                        c.drawText(label, itemView.getRight() - (density * 16f), textY, textPaint);
                    }
                }
                super.onChildDraw(c, rv, viewHolder, dX, dY, actionState, isCurrentlyActive);
            }
        };

        new ItemTouchHelper(swipeCallback).attachToRecyclerView(this.recyclerView);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
        this.c = getContext();
        this.sharedPref = new SharedPref(this.c);
        this.listaModel = new Lista(this.sharedPref);
        this.prodottoModel = new Prodotto(this.sharedPref);
        this.listeActivity = (ListeActivity) getActivity();
        Bundle args = getArguments();
        this.key = args != null ? args.getString(KEY_LISTA, "") : "";
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        this.listeActivity.getAddLista().hide();
        View view = inflater.inflate(R.layout.fragment_prodotti_lista, container, false);
        Context context = view.getContext();

        this.eanProdottoContainer = view.findViewById(R.id.ean_prodotto_container);
        this.eanProdotto = (EditText) view.findViewById(R.id.ean_prodotto);
        this.eanClearButton = (ImageView) view.findViewById(R.id.ean_clear_button);
        this.quickScanBar = view.findViewById(R.id.lista_quick_scan_bar);
        this.quickScanSwitch = (Switch) view.findViewById(R.id.lista_quick_scan_switch);
        this.gestureHint = view.findViewById(R.id.lista_gesture_hint);
        this.emptyView = (TextView) view.findViewById(R.id.prodotti_lista_empty_view);
        this.recyclerView = (RecyclerView) view.findViewById(R.id.prodotti_lista_recycler_view);
        this.recyclerView.setLayoutManager(new LinearLayoutManager(context));

        applyRoundedBg(this.quickScanBar, Color.WHITE, Color.parseColor("#E2E8F0"), 10f);
        this.quickScanSwitch.setChecked(this.quickScanEnabled);
        this.quickScanSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                ProdottiListaFragment.this.quickScanEnabled = isChecked;
                Utils.showToast(ProdottiListaFragment.this.c,
                        isChecked ? "Scansione rapida (+1) attiva" : "Modale quantità attiva");
                ProdottiListaFragment.this.focusScanBox();
            }
        });

        attachSwipeToDelete();

        if (!this.sharedPref.isKeyboardVisible()) {
            this.eanClearButton.setVisibility(View.GONE);
            Utils.disableSoftKeyboardForScanner(this.eanProdotto);
            this.eanProdotto.setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int keyCode, KeyEvent event) {
                    if (!Utils.isScanActionKey(keyCode, event)) {
                        return false;
                    }
                    ProdottiListaFragment.this.search(ProdottiListaFragment.this.eanProdotto.getText().toString());
                    return true;
                }
            });
            this.eanProdotto.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (start == 0 && before == 0 && count > 1) {
                        ProdottiListaFragment.this.isSearchTextPasted(true);
                    }
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (ProdottiListaFragment.this.isSearchTextPasted()) {
                        ProdottiListaFragment.this.isSearchTextPasted(false);
                        ProdottiListaFragment.this.search(s.toString());
                    }
                }
            });
        } else {
            this.eanProdotto.setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int keyCode, KeyEvent event) {
                    if (!Utils.isScanActionKey(keyCode, event)) {
                        return false;
                    }
                    ProdottiListaFragment.this.search(ProdottiListaFragment.this.eanProdotto.getText().toString());
                    return true;
                }
            });
            this.eanProdotto.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    if (!hasFocus || ProdottiListaFragment.this.eanProdotto.getText().toString().length() <= 0) {
                        ProdottiListaFragment.this.eanClearButton.setVisibility(View.GONE);
                    } else {
                        ProdottiListaFragment.this.eanClearButton.setVisibility(View.VISIBLE);
                    }
                }
            });
            this.eanProdotto.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (s.length() > 0) {
                        ProdottiListaFragment.this.eanClearButton.setVisibility(View.VISIBLE);
                    } else {
                        ProdottiListaFragment.this.eanClearButton.setVisibility(View.GONE);
                    }
                }

                @Override
                public void afterTextChanged(Editable s) {
                }
            });
            this.eanClearButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ProdottiListaFragment.this.eanProdotto.getText().clear();
                    ProdottiListaFragment.this.eanProdotto.requestFocus();
                }
            });
        }

        new CaricaLista().execute();
        return view;
    }

    @Override
    public void onPrepareOptionsMenu(Menu menu) {
        MenuItem switchItem = menu.findItem(R.id.app_bar_switch);
        if (switchItem != null && switchItem.getActionView() != null) {
            switchItem.setVisible(true);
            this.completaSwitch = (Switch) switchItem.getActionView().findViewById(R.id.toggle_button);
            syncCompletaSwitch();
        }
        super.onPrepareOptionsMenu(menu);
    }
}
