package cloud.picking.app.pickingcloud.fragments;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.AsyncTask;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.support.v4.content.ContextCompat;
import android.text.Editable;
import android.text.Html;
import android.text.TextWatcher;
import android.view.Display;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.activity.PickingActivity;
import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.Utils;
import cloud.picking.app.pickingcloud.model.DaRiassortire;

public class PickProdottoFragment extends Fragment {
    public static final String INDEX_KEY = "index_key";
    public static final String TAG = "PickProdotto";
    private MenuItem actionProdottoDaRiassortire;
    private MenuItem actionProdottoRiassortito;
    private Button aggiungi;
    private Context c;
    private String code;
    private boolean daRiassortire;
    private boolean compactScreen = false;
    private DaRiassortire daRiassortireModel;
    private TextView descrizione;
    private TextView idprodotto;
    private int index;
    private boolean isSearchTextPasted = false;
    private JSONObject item;
    private TextView notes;
    private PickingActivity pickingActivity;
    private View pickForm;
    private Button precedente;
    private JSONArray prodotti;
    private Float qty;
    private TextView qtyView;
    private EditText quantita;
    private Button salva;
    private TextView scannerizzata;
    private Float scannerizzato;
    private EditText search;
    private SharedPref sharedPref;
    private Button sottrai;
    private Button successivo;
    private TextView ubicazione;
    private TextView mancanteView;
    private Button btnPickTutto;
    private View smistamentoBox;
    private LinearLayout smistamentoList;
    private String forzaScan = "0";
    private boolean isForzaScanEnabled = true;
    private boolean isUpdatingQuantitaText = false;
    private boolean isSaving = false;

    private interface ConfirmationCallback {
        void onPositiveButtonClick();
    }

    private class Riassortimento extends AsyncTask<Integer, Void, Void> {
        private Riassortimento() {
        }

        @Override
        protected Void doInBackground(Integer... params) {
            String pid = PickProdottoFragment.this.item.has("pid")
                    ? PickProdottoFragment.this.item.optString("pid", "")
                    : PickProdottoFragment.this.item.optString("IdProdotto", "");
            PickProdottoFragment.this.daRiassortireModel.setRiassortimento(pid, params[0]);
            return null;
        }
    }

    private Float getMaxAddableQty() {
        float ordered = this.qty != null ? this.qty : 0.0f;
        float picked = this.scannerizzato != null ? this.scannerizzato : 0.0f;
        float remaining = Utils.floatRound(ordered - picked, 3);
        return remaining > 0.0f ? remaining : 0.0f;
    }

    private void notifyMaxQtyExceeded(Float maxAddable) {
        Utils.playErrorTone();
        Utils.showToast(this.c, "Quantità massima indicabile: " + Utils.formatQuantity(maxAddable, this.qty));
    }

    private void addQuantita(Float delta) {
        Float maxAddable = getMaxAddableQty();
        Float current = getFloatQuantita();
        float base = current == null ? 0.0f : current;
        float next = Utils.floatRound(base + delta, 3);
        if (delta > 0.0f && base >= maxAddable) {
            setQuantita(maxAddable);
            notifyMaxQtyExceeded(maxAddable);
            return;
        }
        if (next > maxAddable) {
            next = maxAddable;
            notifyMaxQtyExceeded(maxAddable);
        } else if (next < 0.0f) {
            next = 0.0f;
        }
        setQuantita(next);
    }

    private void aggiornaOrdine(String forzaScan, Runnable onAfterSave) {
        try {
            Float addQty = getFloatQuantita();
            if (addQty != null) {
                Float maxAddable = getMaxAddableQty();
                if (addQty > maxAddable) {
                    addQty = maxAddable;
                }
                if (addQty < 0.0f) {
                    addQty = 0.0f;
                }
                float baseScanned = this.scannerizzato != null ? this.scannerizzato : 0.0f;
                float newTotal = Utils.floatRound(baseScanned + addQty, 3);
                if (this.qty != null && newTotal > this.qty) {
                    newTotal = this.qty;
                }
                this.scannerizzato = newTotal;
                this.item.put("Scannerizzato", String.valueOf(this.scannerizzato));
                this.scannerizzata.setText(Utils.formatQuantity(this.scannerizzato, this.qty));
                updateScannerizzataStyle();
                setQuantita(0.0f);
            }
            String ido = this.item.has("ido")
                    ? this.item.optString("ido", "")
                    : this.item.optString("IdOrdine", "");
            String rigaId = this.item.has("IdRigaOrdine")
                    ? this.item.optString("IdRigaOrdine", "")
                    : this.item.optString("IdRiga", "");
            this.pickingActivity.aggiornaOrdine(
                    ido,
                    rigaId,
                    String.valueOf(this.scannerizzato != null ? this.scannerizzato : 0.0f),
                    forzaScan,
                    onAfterSave);
        } catch (Exception e) {
            this.isSaving = false;
            if (this.salva != null && this.pickForm != null && this.pickForm.getVisibility() == View.VISIBLE) {
                this.salva.setEnabled(true);
            }
            e.printStackTrace();
        }
    }

    private void updateScannerizzataStyle() {
        Float maxAddable = getMaxAddableQty();
        if (this.mancanteView != null) {
            this.mancanteView.setText(Utils.formatQuantity(maxAddable, this.qty));
            this.mancanteView.setTextColor(maxAddable <= 0.0f
                    ? Color.parseColor("#059669")
                    : Color.parseColor("#D97706"));
        }
        if (this.btnPickTutto != null) {
            if (maxAddable > 0.0f) {
                this.btnPickTutto.setText("TUTTO (+" + Utils.formatQuantity(maxAddable, this.qty) + ")");
                this.btnPickTutto.setEnabled(true);
            } else {
                this.btnPickTutto.setText("COMPLETO");
                this.btnPickTutto.setEnabled(false);
            }
        }
        if (this.scannerizzato != null && this.qty != null && this.scannerizzato >= this.qty && this.qty > 0.0f) {
            this.scannerizzata.setTextColor(Color.parseColor("#059669"));
        } else {
            this.scannerizzata.setTextColor(Color.parseColor("#DC2626"));
        }
        updateSmistamentoBox();
    }

    private void updateSmistamentoBox() {
        if (this.smistamentoBox == null || this.smistamentoList == null || this.item == null) {
            return;
        }
        JSONArray breakdown = this.item.optJSONArray("ordini_breakdown");
        boolean isMultiGrouped = this.pickingActivity != null
                && this.pickingActivity.getIdOrdini() != null
                && this.pickingActivity.getIdOrdini().size() > 1
                && this.pickingActivity.isModalitaPrelievo();
        if (!isMultiGrouped || breakdown == null || breakdown.length() <= 1) {
            this.smistamentoBox.setVisibility(View.GONE);
            return;
        }

        this.smistamentoBox.setVisibility(View.VISIBLE);
        this.smistamentoList.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        float baseScanned = this.scannerizzato != null ? this.scannerizzato : 0.0f;
        Float pendingAdd = getFloatQuantita();
        float simulatedTotal = Utils.floatRound(baseScanned + (pendingAdd != null && pendingAdd > 0.0f ? pendingAdd : 0.0f), 3);

        for (int i = 0; i < breakdown.length(); i++) {
            JSONObject entry = breakdown.optJSONObject(i);
            if (entry == null) {
                continue;
            }
            String ordNum = entry.optString("IdOrdine", entry.optString("ido", ""));
            String prioLbl = entry.optString("PrioritaLabel", "");
            String rawColor = entry.optString("PrioritaColore", "");
            String customer = entry.optString("DeliveryName", "");
            float ordQty = Utils.floatRound(Float.parseFloat(entry.optString("Qty", "0").replace(',', '.')), 3);
            float assigned = Utils.floatRound(Math.min(ordQty, Math.max(0.0f, simulatedTotal)), 3);
            simulatedTotal = Utils.floatRound(Math.max(0.0f, simulatedTotal - assigned), 3);
            boolean isDone = assigned >= ordQty && ordQty > 0.0f;

            LinearLayout row = new LinearLayout(this.c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int padH = (int) (density * 8);
            int padV = (int) (density * 5);
            row.setPadding(padH, padV, padH, padV);

            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setCornerRadius(density * 5);
            rowBg.setColor(Color.WHITE);
            rowBg.setStroke(Math.max(1, (int) density),
                    isDone ? Color.parseColor("#6EE7B7") : Color.parseColor("#CBD5E1"));
            row.setBackground(rowBg);

            if (!prioLbl.isEmpty()) {
                TextView prioBadge = new TextView(this.c);
                prioBadge.setText(prioLbl);
                prioBadge.setTextSize(9.5f);
                prioBadge.setTypeface(null, Typeface.BOLD);
                prioBadge.setPadding((int) (density * 6), (int) (density * 1), (int) (density * 6), (int) (density * 1));
                GradientDrawable pBg = new GradientDrawable();
                pBg.setCornerRadius(density * 8);
                if (!rawColor.isEmpty()) {
                    int col = Color.parseColor("#64748B");
                    try {
                        col = Color.parseColor(rawColor);
                    } catch (IllegalArgumentException ignored) {
                    }
                    pBg.setColor(col);
                    double lum = (0.299 * Color.red(col) + 0.587 * Color.green(col) + 0.114 * Color.blue(col)) / 255.0;
                    prioBadge.setTextColor(lum > 0.68 ? Color.parseColor("#1E293B") : Color.WHITE);
                } else {
                    pBg.setColor(Color.parseColor("#E2E8F0"));
                    prioBadge.setTextColor(Color.parseColor("#1E293B"));
                }
                prioBadge.setBackground(pBg);
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pLp.rightMargin = (int) (density * 6);
                prioBadge.setLayoutParams(pLp);
                row.addView(prioBadge);
            }

            TextView leftText = new TextView(this.c);
            leftText.setTextSize(11.5f);
            leftText.setTextColor(Color.parseColor("#0F172A"));
            String custShort = customer.length() > 16 ? (customer.substring(0, 15) + "…") : customer;
            leftText.setText(Html.fromHtml("<b>Ord. " + ordNum + "</b>" + (!custShort.isEmpty() ? (" <font color='#64748B'>(" + custShort + ")</font>") : "")));
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
            leftText.setLayoutParams(lLp);
            row.addView(leftText);

            TextView rightText = new TextView(this.c);
            rightText.setTextSize(11.5f);
            rightText.setTypeface(null, Typeface.BOLD);
            rightText.setTextColor(isDone ? Color.parseColor("#047857") : Color.parseColor("#B45309"));
            rightText.setText(Utils.formatQuantity(assigned, ordQty) + " / " + Utils.formatQuantity(ordQty) + (isDone ? " ✓" : ""));
            row.addView(rightText);

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                rowLp.topMargin = (int) (density * 4);
            }
            row.setLayoutParams(rowLp);
            this.smistamentoList.addView(row);
        }
    }

    public int getIndex() {
        return this.index;
    }

    private void showPickForm(boolean show, String isForzaScan) {
        this.forzaScan = isForzaScan != null ? isForzaScan : "0";
        if (this.pickForm == null || this.salva == null) {
            return;
        }
        if (show) {
            this.pickForm.setVisibility(View.VISIBLE);
            this.salva.setVisibility(View.VISIBLE);
            this.salva.setEnabled(!this.isSaving);
        } else {
            this.pickForm.setVisibility(View.INVISIBLE);
            this.salva.setVisibility(View.INVISIBLE);
            this.salva.setEnabled(false);
        }
        updateSalvaButtonLabel();
    }

    private void updateSalvaButtonLabel() {
        if (this.salva == null) {
            return;
        }
        Float maxAddable = getMaxAddableQty();
        if (maxAddable != null && maxAddable <= 0.0f) {
            this.salva.setText("Conferma (0)");
            return;
        }
        Float pending = getFloatQuantita();
        if (pending != null && pending > 0.0f) {
            this.salva.setText("Salva (+" + Utils.formatQuantity(pending, this.qty) + ")");
        } else {
            this.salva.setText(R.string.salva);
        }
    }

    public boolean hasUnsavedQuantity() {
        if (this.pickForm == null || this.pickForm.getVisibility() != View.VISIBLE) {
            return false;
        }
        Float pending = getFloatQuantita();
        return pending != null && pending > 0.0f;
    }

    public void handlePendingNavigation(final Runnable proceedAction) {
        if (!hasUnsavedQuantity()) {
            proceedAction.run();
            return;
        }
        if (this.isSaving) {
            return;
        }
        String mode = this.sharedPref.getUnsavedQtyAction();
        if (SharedPref.UNSAVED_QTY_DISCARD.equals(mode)) {
            proceedAction.run();
            return;
        }
        if (SharedPref.UNSAVED_QTY_SAVE.equals(mode)) {
            salvaQuantita(this.forzaScan, proceedAction);
            return;
        }
        Float pending = getFloatQuantita();
        String qtyLabel = Utils.formatQuantity(pending != null ? pending : 0.0f, this.qty);
        new AlertDialog.Builder(this.c)
                .setTitle("Quantità non salvata")
                .setMessage("Hai una quantità temporanea di " + qtyLabel + " non ancora salvata. Cosa vuoi fare?")
                .setPositiveButton("Salva e continua", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        PickProdottoFragment.this.salvaQuantita(PickProdottoFragment.this.forzaScan, proceedAction);
                    }
                })
                .setNeutralButton("Scarta", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        proceedAction.run();
                    }
                })
                .setNegativeButton("Annulla", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        PickProdottoFragment.this.focusSearchBox();
                    }
                })
                .create()
                .show();
    }

    public void onSaveFinished(boolean success) {
        this.isSaving = false;
        if (this.salva != null && this.pickForm != null && this.pickForm.getVisibility() == View.VISIBLE) {
            this.salva.setEnabled(true);
        }
        updateSalvaButtonLabel();
        focusSearchBox();
    }

    private Float getFloatQuantita() {
        String text = this.quantita.getText().toString().trim().replace(',', '.');
        if (Utils.isFloat(text)) {
            return Utils.floatRound(Float.parseFloat(text), 3);
        }
        return null;
    }

    private boolean isSearchTextPasted() {
        return this.isSearchTextPasted;
    }

    private void isSearchTextPasted(boolean value) {
        this.isSearchTextPasted = value;
    }

    private void loadMenuButtons() {
        if (this.actionProdottoRiassortito == null || this.actionProdottoDaRiassortire == null) {
            return;
        }
        if (getDaRiassortire()) {
            this.actionProdottoRiassortito.setVisible(true);
            this.actionProdottoDaRiassortire.setVisible(false);
        } else {
            this.actionProdottoDaRiassortire.setVisible(true);
            this.actionProdottoRiassortito.setVisible(false);
        }
    }

    private void focusSearchBox() {
        if (this.search == null) {
            return;
        }
        this.search.setFocusableInTouchMode(true);
        this.search.requestFocus();
        this.search.post(new Runnable() {
            @Override
            public void run() {
                if (PickProdottoFragment.this.search != null) {
                    PickProdottoFragment.this.search.requestFocus();
                    Utils.hideSoftKeyboard(PickProdottoFragment.this.search);
                }
            }
        });
    }

    /**
     * Aggiorna i campi del prodotto direttamente in questa schermata senza chiudere e riaprire il fragment.
     */
    public void loadProductAtIndex(int newIndex, String scannedCode) {
        this.isSaving = false;
        this.prodotti = this.pickingActivity.getProdotti();
        int total = this.prodotti != null ? this.prodotti.length() : 0;
        if (total <= 0 || newIndex < 0 || newIndex >= total) {
            return;
        }
        this.index = newIndex;
        Bundle args = getArguments();
        if (args != null) {
            args.putInt(INDEX_KEY, newIndex);
            args.putInt("position", newIndex);
        }
        this.item = this.prodotti.optJSONObject(this.index);
        try {
            if (this.item != null) {
                this.descrizione.setText(this.item.optString("pde", ""));
                String notesStr = this.item.has("notes") ? this.item.optString("notes", "").trim() : this.item.optString("Notes", "").trim();
                if (!notesStr.isEmpty() && !"null".equalsIgnoreCase(notesStr)) {
                    String displayNote = notesStr.toLowerCase(java.util.Locale.ITALY).startsWith("note:")
                            ? notesStr
                            : ("Note: " + notesStr);
                    this.notes.setText(displayNote);
                    this.notes.setVisibility(View.VISIBLE);
                } else {
                    this.notes.setVisibility(View.GONE);
                }
                String itemPid = this.item.has("pid") ? this.item.optString("pid", "") : this.item.optString("IdProdotto", "");
                if (this.pickingActivity != null
                        && this.pickingActivity.getIdOrdini() != null
                        && this.pickingActivity.getIdOrdini().size() > 1
                        && !this.pickingActivity.isModalitaPrelievo()) {
                    String ordNum = this.item.optString("IdOrdine", this.item.optString("ido", "")).trim();
                    if (!ordNum.isEmpty()) {
                        this.idprodotto.setText(itemPid + " (Ord. " + ordNum + ")");
                    } else {
                        this.idprodotto.setText(itemPid);
                    }
                } else {
                    this.idprodotto.setText(itemPid);
                }
                String ubiStr = this.item.optString("pub", "").trim();
                if (!ubiStr.isEmpty() && !"null".equalsIgnoreCase(ubiStr)) {
                    this.ubicazione.setText(ubiStr);
                    this.ubicazione.setVisibility(View.VISIBLE);
                } else {
                    this.ubicazione.setText("");
                    this.ubicazione.setVisibility(View.GONE);
                }

                this.qty = Utils.floatRound(Float.valueOf(this.item.optString("Qty", "0").replace(',', '.')), 3);
                this.scannerizzato = Utils.floatRound(Float.valueOf(this.item.optString("Scannerizzato", "0").replace(',', '.')), 3);

                this.qtyView.setText(Utils.formatQuantity(this.qty));
                this.scannerizzata.setText(Utils.formatQuantity(this.scannerizzato, this.qty));

                updateScannerizzataStyle();
                setQuantita(0.0f);
                setDaRiassortire(this.daRiassortireModel.isProdottoDaRiassortire(itemPid));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (this.isForzaScanEnabled) {
            showPickForm(false, "0");
        } else {
            showPickForm(true, "0");
        }

        loadMenuButtons();
        this.pickingActivity.invalidateOptionsMenu();
        this.pickingActivity.updateHeaderSubtitle("Prodotto " + (this.index + 1) + " di " + total);

        this.search.getText().clear();
        if (scannedCode != null && !scannedCode.isEmpty()) {
            this.search.setText(scannedCode);
            search(scannedCode);
        } else {
            focusSearchBox();
        }
    }

    private boolean matchesProduct(JSONObject prod, String barcode) {
        if (prod == null || barcode == null || barcode.isEmpty()) {
            return false;
        }
        String prodPid = prod.has("pid") ? prod.optString("pid", "") : prod.optString("IdProdotto", "");
        String prodBarcode = prod.optString("BarCode", "");
        if (prodPid.equalsIgnoreCase(barcode) || (!prodBarcode.isEmpty() && prodBarcode.equalsIgnoreCase(barcode))) {
            return true;
        }
        JSONArray codes = prod.optJSONArray("codes");
        if (codes != null) {
            for (int j = 0; j < codes.length(); j++) {
                if (Utils.sanitizeBarcode(codes.optString(j, "")).equalsIgnoreCase(barcode)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void search(String rawBarcode) {
        String barcode = Utils.sanitizeBarcode(rawBarcode);
        this.search.getText().clear();
        focusSearchBox();
        if (barcode.isEmpty()) {
            return;
        }

        if (matchesProduct(this.item, barcode)) {
            showPickForm(true, "0");
            Float maxAddable = getMaxAddableQty();
            if (maxAddable <= 0.0f) {
                setQuantita(0.0f);
                String evasaLbl = Utils.formatQuantity(this.scannerizzato, this.qty);
                String qtyLbl = Utils.formatQuantity(this.qty);
                Utils.showToast(this.c, "Prodotto verificato (già completo " + evasaLbl + "/" + qtyLbl + ")");
            } else if (this.sharedPref.isAutoAddQty()) {
                Float current = getFloatQuantita();
                float base = current == null ? 0.0f : current;
                float remainingToAdd = Utils.floatRound(maxAddable - base, 3);
                if (remainingToAdd <= 0.0f) {
                    setQuantita(maxAddable);
                    notifyMaxQtyExceeded(maxAddable);
                } else {
                    addQuantita(remainingToAdd < 1.0f ? remainingToAdd : 1.0f);
                }
            }
            focusSearchBox();
        } else {
            Utils.showToast(this.c, "Codice " + barcode + " non corrisponde al prodotto corrente");
            Utils.playErrorTone();
            if (this.sharedPref.isSoundOnError()) {
                Utils.playErrorSound(this.c, R.raw.error);
            }
            focusSearchBox();
        }
    }

    private void setQuantita(Float value) {
        Float rounded = Utils.floatRound(value, 3);
        Float maxAddable = getMaxAddableQty();
        if (rounded < 0.0f) {
            rounded = 0.0f;
        } else if (rounded > maxAddable) {
            rounded = maxAddable;
        }
        this.isUpdatingQuantitaText = true;
        try {
            String formatted = Utils.formatQuantity(rounded, this.qty);
            this.quantita.setText(formatted);
            this.quantita.setSelection(formatted.length());
        } finally {
            this.isUpdatingQuantitaText = false;
        }
        updateSalvaButtonLabel();
        updateSmistamentoBox();
    }

    private void showAlertDialog(int titleRes, String message, final ConfirmationCallback callback) {
        new AlertDialog.Builder(this.c)
                .setTitle(titleRes)
                .setMessage(Html.fromHtml(message))
                .setNegativeButton(android.R.string.no, null)
                .setPositiveButton(android.R.string.yes, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        callback.onPositiveButtonClick();
                    }
                })
                .create()
                .show();
    }

    public void clear() {
        this.search.getText().clear();
        this.descrizione.setText("");
        this.notes.setText("");
        this.idprodotto.setText("");
        this.ubicazione.setText("");
        this.scannerizzata.setText("");
        this.quantita.getText().clear();
    }

    public boolean getDaRiassortire() {
        return this.daRiassortire;
    }

    public void setDaRiassortire(boolean value) {
        this.daRiassortire = value;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        this.c = getContext();
        this.sharedPref = new SharedPref(this.c);
        this.pickingActivity = (PickingActivity) getActivity();
        this.daRiassortireModel = this.pickingActivity.getDaRiassortire();

        View view = inflater.inflate(R.layout.fragment_pick_prodotto, container, false);
        this.search = (EditText) view.findViewById(R.id.searchEditText);
        this.descrizione = (TextView) view.findViewById(R.id.pick_descrizione);
        this.notes = (TextView) view.findViewById(R.id.pick_notes);
        this.idprodotto = (TextView) view.findViewById(R.id.pick_idprodotto);
        this.ubicazione = (TextView) view.findViewById(R.id.pick_ubicazione);
        this.qtyView = (TextView) view.findViewById(R.id.pick_qty);
        this.scannerizzata = (TextView) view.findViewById(R.id.pick_scannerizzata);
        this.mancanteView = (TextView) view.findViewById(R.id.pick_mancante);
        this.btnPickTutto = (Button) view.findViewById(R.id.btn_pick_tutto);
        this.smistamentoBox = view.findViewById(R.id.pick_smistamento_box);
        this.smistamentoList = (LinearLayout) view.findViewById(R.id.pick_smistamento_list);
        this.quantita = (EditText) view.findViewById(R.id.quantita);
        this.aggiungi = (Button) view.findViewById(R.id.aggiungi);
        this.sottrai = (Button) view.findViewById(R.id.sottrai);
        this.salva = (Button) view.findViewById(R.id.salva);
        this.successivo = (Button) view.findViewById(R.id.successivo);
        this.precedente = (Button) view.findViewById(R.id.precedente);
        this.pickForm = view.findViewById(R.id.pick_form);
        this.aggiungi.setClickable(true);

        TextView labelQta = (TextView) view.findViewById(R.id.labelQta);
        if (labelQta != null) {
            labelQta.setText(this.pickingActivity.isModalitaPrelievo() ? "Q.TÀ TOTALE" : "RICHIESTA");
        }

        if (this.btnPickTutto != null) {
            this.btnPickTutto.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Float maxAddable = PickProdottoFragment.this.getMaxAddableQty();
                    if (maxAddable != null && maxAddable > 0.0f) {
                        PickProdottoFragment.this.setQuantita(maxAddable);
                    }
                    PickProdottoFragment.this.focusSearchBox();
                }
            });
        }

        if (!this.sharedPref.isKeyboardVisible()) {
            Utils.disableSoftKeyboardForScanner(this.search);
        }

        this.search.setNextFocusDownId(R.id.searchEditText);
        this.search.setNextFocusForwardId(R.id.searchEditText);
        focusSearchBox();
        this.search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH
                        || actionId == EditorInfo.IME_ACTION_DONE
                        || actionId == EditorInfo.IME_ACTION_NEXT
                        || actionId == EditorInfo.IME_ACTION_GO
                        || actionId == EditorInfo.IME_ACTION_UNSPECIFIED) {
                    PickProdottoFragment.this.search(PickProdottoFragment.this.search.getText().toString());
                    return true;
                }
                return false;
            }
        });
        this.search.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (Utils.isScanActionKey(keyCode, event)) {
                    PickProdottoFragment.this.search(PickProdottoFragment.this.search.getText().toString());
                    return true;
                }
                if (event != null && Utils.isScanKeyCode(keyCode)) {
                    PickProdottoFragment.this.focusSearchBox();
                    return true;
                }
                return false;
            }
        });
        this.search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (start == 0 && before == 0 && count > 1) {
                    PickProdottoFragment.this.isSearchTextPasted(true);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (PickProdottoFragment.this.isSearchTextPasted()) {
                    PickProdottoFragment.this.isSearchTextPasted(false);
                    PickProdottoFragment.this.search(s.toString());
                }
            }
        });

        JSONObject auth = this.sharedPref.getAuth();
        this.isForzaScanEnabled = auth == null
                || auth.optInt("app_forza_scan", 1) == 1
                || "true".equalsIgnoreCase(auth.optString("app_forza_scan", ""));
        if (this.isForzaScanEnabled) {
            View.OnClickListener forzaScanClickListener = new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (PickProdottoFragment.this.pickForm.getVisibility() == View.VISIBLE) {
                        return;
                    }
                    new AlertDialog.Builder(PickProdottoFragment.this.c)
                            .setTitle("Conferma")
                            .setMessage("Vuoi procedere all'inserimento della quantità anche se non hai scannerizzato il prodotto?")
                            .setNegativeButton(android.R.string.no, null)
                            .setPositiveButton("SI (sconsigliato)", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    PickProdottoFragment.this.showPickForm(true, "1");
                                    PickProdottoFragment.this.focusSearchBox();
                                }
                            })
                            .create()
                            .show();
                }
            };
            this.idprodotto.setOnClickListener(forzaScanClickListener);
            this.idprodotto.setFocusable(false);
            this.idprodotto.setFocusableInTouchMode(false);
            View codContainer = view.findViewById(R.id.pick_cod_container);
            if (codContainer != null) {
                codContainer.setOnClickListener(forzaScanClickListener);
                codContainer.setFocusable(false);
                codContainer.setFocusableInTouchMode(false);
            }
        }

        int initialIndex = getArguments() != null ? getArguments().getInt(INDEX_KEY, 0) : 0;
        loadProductAtIndex(initialIndex, null);

        this.quantita.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (PickProdottoFragment.this.isUpdatingQuantitaText) {
                    return;
                }
                String text = s.toString().trim().replace(',', '.');
                if (text.isEmpty() || ".".equals(text)) {
                    PickProdottoFragment.this.updateSalvaButtonLabel();
                    return;
                }
                if (Utils.isFloat(text)) {
                    Float entered = Utils.floatRound(Float.parseFloat(text), 3);
                    Float maxAddable = PickProdottoFragment.this.getMaxAddableQty();
                    if (entered > maxAddable) {
                        PickProdottoFragment.this.setQuantita(maxAddable);
                        PickProdottoFragment.this.notifyMaxQtyExceeded(maxAddable);
                    } else {
                        PickProdottoFragment.this.updateSalvaButtonLabel();
                        PickProdottoFragment.this.updateSmistamentoBox();
                    }
                }
            }
        });

        this.aggiungi.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PickProdottoFragment.this.addQuantita(1.0f);
                PickProdottoFragment.this.focusSearchBox();
            }
        });
        this.sottrai.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PickProdottoFragment.this.addQuantita(-1.0f);
                PickProdottoFragment.this.focusSearchBox();
            }
        });
        this.salva.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PickProdottoFragment.this.salvaQuantita();
            }
        });

        final int totalProdotti = this.prodotti != null ? this.prodotti.length() : 0;
        if (totalProdotti > 1) {
            this.precedente.setEnabled(true);
            this.precedente.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    final int prevIndex = (PickProdottoFragment.this.index - 1 + totalProdotti) % totalProdotti;
                    PickProdottoFragment.this.handlePendingNavigation(new Runnable() {
                        @Override
                        public void run() {
                            PickProdottoFragment.this.loadProductAtIndex(prevIndex, null);
                        }
                    });
                }
            });
            this.successivo.setEnabled(true);
            this.successivo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    final int nextIndex = (PickProdottoFragment.this.index + 1) % totalProdotti;
                    PickProdottoFragment.this.handlePendingNavigation(new Runnable() {
                        @Override
                        public void run() {
                            PickProdottoFragment.this.loadProductAtIndex(nextIndex, null);
                        }
                    });
                }
            });
        } else {
            this.precedente.setEnabled(false);
            this.successivo.setEnabled(false);
        }

        if (getArguments().containsKey("code")) {
            this.code = getArguments().getString("code");
            getArguments().remove("code");
        }
        return view;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem menuItem) {
        try {
            int itemId = menuItem.getItemId();
            if (itemId == R.id.action_prodotto_da_riassortire) {
                showAlertDialog(
                        R.string.segnala_riassortimento,
                        getString(R.string.segnala_riassortimento_messaggio,
                                "<b>" + this.item.optString("pde", "") + "</b>"),
                        new ConfirmationCallback() {
                            @Override
                            public void onPositiveButtonClick() {
                                PickProdottoFragment.this.setDaRiassortire(true);
                                PickProdottoFragment.this.loadMenuButtons();
                                new Riassortimento().execute(DaRiassortire.DA_RIASSORTIRE);
                            }
                        });
            } else if (itemId == R.id.action_prodotto_riassortito) {
                showAlertDialog(
                        R.string.segnala_come_riassortito,
                        getString(R.string.segnala_come_riassortito_messaggio,
                                "<b>" + this.item.optString("pde", "") + "</b>"),
                        new ConfirmationCallback() {
                            @Override
                            public void onPositiveButtonClick() {
                                PickProdottoFragment.this.setDaRiassortire(false);
                                PickProdottoFragment.this.loadMenuButtons();
                                new Riassortimento().execute(DaRiassortire.RIASSORTITO);
                            }
                        });
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return super.onOptionsItemSelected(menuItem);
    }

    @Override
    public void onPrepareOptionsMenu(Menu menu) {
        this.actionProdottoDaRiassortire = menu.findItem(R.id.action_prodotto_da_riassortire);
        this.actionProdottoRiassortito = menu.findItem(R.id.action_prodotto_riassortito);
        loadMenuButtons();
        super.onPrepareOptionsMenu(menu);
    }

    @Override
    public void onStart() {
        super.onStart();
        int total = this.prodotti != null ? this.prodotti.length() : 0;
        if (total > 0) {
            this.pickingActivity.updateHeaderSubtitle("Prodotto " + (this.index + 1) + " di " + total);
        }
        if (this.code != null) {
            this.search.setText(this.code);
            search(this.code);
            this.code = null;
        }
        focusSearchBox();
    }

    @Override
    public void onResume() {
        super.onResume();
        focusSearchBox();
    }

    public void salvaQuantita() {
        salvaQuantita(this.forzaScan, null);
    }

    public void salvaQuantita(final String forzaScan) {
        salvaQuantita(forzaScan, null);
    }

    public void salvaQuantita(final String forzaScan, final Runnable onAfterSave) {
        if (this.isSaving) {
            return;
        }
        Float currentQty = getFloatQuantita();
        if (currentQty == null || currentQty < 0.0f) {
            Utils.showToast(this.c, "La quantità inserita non è valida");
            Utils.playErrorTone();
            focusSearchBox();
            return;
        }
        Float maxAddable = getMaxAddableQty();
        boolean isAlreadyComplete = maxAddable != null && maxAddable <= 0.0f;
        if (currentQty <= 0.0f && !isAlreadyComplete) {
            Utils.showToast(this.c, "Inserisci una quantità maggiore di 0");
            Utils.playErrorTone();
            focusSearchBox();
            return;
        }
        if (currentQty > maxAddable) {
            setQuantita(maxAddable);
            notifyMaxQtyExceeded(maxAddable);
            focusSearchBox();
            return;
        }
        this.isSaving = true;
        if (this.salva != null) {
            this.salva.setEnabled(false);
        }
        if (isAlreadyComplete && currentQty <= 0.0f) {
            this.pickingActivity.onProdottoVerificatoZero(onAfterSave);
            return;
        }
        aggiornaOrdine(forzaScan, onAfterSave);
    }
}
