package cloud.picking.app.pickingcloud.activity;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.support.v7.app.AppCompatActivity;
import android.support.v7.widget.Toolbar;
import android.text.Editable;
import android.text.Html;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.Utils;
import cloud.picking.app.pickingcloud.model.Prodotto;
import cloud.picking.app.pickingcloud.model.UbicazioneTemporanea;

public class UbicazioneActivity extends AppCompatActivity {
    private static final String TAG = "Ubicazione";

    private SharedPref sharedPref;
    private Prodotto prodotti;
    private UbicazioneTemporanea ubicazioniTemporanee;
    private boolean keyboardVisible = false;

    private ScrollView ubiScroll;
    private View eanProdottoWrapper;
    private LinearLayout cardStep1;
    private TextView step1Badge;
    private TextView step1FocusPill;
    private TextView btnCambiaProdotto;
    private EditText eanProdotto;
    private ImageView eanClearButton;
    private ProgressBar progress;

    private LinearLayout eanInfo;
    private LinearLayout ubiHeroBox;
    private TextView ubiHeroLabel;
    private TextView ultimaUbicazioneView;
    private LinearLayout ubiDispBox;
    private TextView ubiDispLabel;
    private TextView ubiDispVal;
    private TextView ubiDispUnit;
    private TextView descrizioneView;

    private LinearLayout cardStep2;
    private TextView step2Badge;
    private TextView step2FocusPill;
    private EditText eanUbicazione;
    private ImageView ubiClearButton;
    private TextView ubiErrorBanner;
    private TextView ubiHintText;

    private Button btnAssegna;
    private TextView txtPendingUbicazioni;

    private JSONObject currentProduct = null;
    private boolean isUpdatingProductText = false;
    private boolean isUpdatingLocationText = false;
    private boolean isProductTextPasted = false;
    private boolean isLocationTextPasted = false;
    private String pendingProductReplacement = null;
    private String pendingLocationReplacement = null;
    private boolean isSaving = false;
    private boolean isImeOpen = false;

    private class PreloadCatalog extends AsyncTask<Void, Void, Integer> {
        @Override
        protected Integer doInBackground(Void... voids) {
            UbicazioneActivity.this.prodotti.load();
            UbicazioneActivity.this.ubicazioniTemporanee.load();
            return UbicazioneActivity.this.ubicazioniTemporanee.get().length();
        }

        @Override
        protected void onPostExecute(Integer pendingCount) {
            if (!isFinishing() && !isDestroyed() && pendingCount != null) {
                updatePendingCounter(pendingCount);
            }
        }
    }

    private class CercaProdotto extends AsyncTask<String, Void, JSONObject> {
        private String searchedCode = "";

        @Override
        protected void onPreExecute() {
            super.onPreExecute();
            showProgress(true);
        }

        @Override
        protected JSONObject doInBackground(String... params) {
            if (params.length <= 0) {
                return null;
            }
            this.searchedCode = Utils.sanitizeBarcode(params[0]);
            if (this.searchedCode.isEmpty()) {
                return null;
            }
            return UbicazioneActivity.this.prodotti.getProdottoByEAN(this.searchedCode);
        }

        @Override
        protected void onPostExecute(JSONObject prod) {
            super.onPostExecute(prod);
            if (isFinishing() || isDestroyed()) {
                return;
            }
            showProgress(false);
            if (prod == null) {
                Utils.showToast(UbicazioneActivity.this, getString(R.string.errore_prodotto_non_trovato));
                playScanErrorFeedback();
                setProductTextSafe("");
                enterPhase1WaitProduct();
                return;
            }
            enterPhase2WaitLocation(prod, this.searchedCode);
        }
    }

    private class SalvaUbicazione extends AsyncTask<String, Void, Boolean> {
        private String savedUbi = "";

        @Override
        protected void onPreExecute() {
            super.onPreExecute();
            UbicazioneActivity.this.isSaving = true;
            updateAssignButtonState();
            showProgress(true);
        }

        @Override
        protected Boolean doInBackground(String... params) {
            if (params.length == 2) {
                String pid = Utils.sanitizeBarcode(params[0]);
                String ubi = Utils.sanitizeBarcode(params[1]);
                this.savedUbi = ubi;
                if (!pid.isEmpty() && !ubi.isEmpty()) {
                    UbicazioneActivity.this.ubicazioniTemporanee.save(pid, ubi);
                    UbicazioneActivity.this.prodotti.updateUbicazione(pid, ubi);
                    return true;
                }
            }
            return false;
        }

        @Override
        protected void onPostExecute(Boolean saved) {
            super.onPostExecute(saved);
            UbicazioneActivity.this.isSaving = false;
            if (isFinishing() || isDestroyed()) {
                return;
            }
            showProgress(false);
            if (Boolean.TRUE.equals(saved)) {
                Utils.showToast(UbicazioneActivity.this,
                        getString(R.string.nuova_ubicazione_salvata) + ": " + this.savedUbi);
                updatePendingCounter(UbicazioneActivity.this.ubicazioniTemporanee.get().length());
                enterPhase1WaitProduct();
            } else {
                Utils.showToast(UbicazioneActivity.this, getString(R.string.errore_prodotto_non_trovato));
                playScanErrorFeedback();
                updateAssignButtonState();
                focusActiveField(true);
            }
        }
    }

    private void playScanErrorFeedback() {
        Utils.playErrorTone();
        if (this.sharedPref != null && this.sharedPref.isSoundOnError()) {
            Utils.playErrorSound(this, R.raw.error);
        }
    }

    private void showProgress(boolean show) {
        if (this.progress != null) {
            this.progress.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    private void setProductTextSafe(String text) {
        this.isUpdatingProductText = true;
        try {
            this.eanProdotto.setText(text);
            if (text != null && !text.isEmpty()) {
                this.eanProdotto.setSelection(text.length());
            }
        } finally {
            this.isUpdatingProductText = false;
        }
    }

    private void setLocationTextSafe(String text) {
        this.isUpdatingLocationText = true;
        try {
            this.eanUbicazione.setText(text);
            if (text != null && !text.isEmpty()) {
                this.eanUbicazione.setSelection(text.length());
            }
        } finally {
            this.isUpdatingLocationText = false;
        }
        updateLocationClearButton();
        updateAssignButtonState();
    }

    private void configureInputMode(EditText editText) {
        if (!this.keyboardVisible) {
            Utils.disableSoftKeyboardForScanner(editText);
        } else {
            editText.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            // Non apre MAI la tastiera da sola al cambio focus automatico (lettore barcode pronto);
            // si apre solo se l'operatore tocca esplicitamente il campo per scrivere a mano.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                editText.setShowSoftInputOnFocus(false);
            }
        }
    }

    private void showSoftKeyboardOnTap(final EditText target) {
        if (!this.keyboardVisible || target == null || !target.isEnabled()) {
            return;
        }
        target.requestFocus();
        target.post(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed() || !target.isEnabled()) {
                    return;
                }
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT);
                }
            }
        });
    }

    private void applyKeyboardCompactLayout(boolean imeOpen) {
        if (this.isImeOpen == imeOpen) {
            return;
        }
        this.isImeOpen = imeOpen;
        boolean compactPhase2 = imeOpen && this.currentProduct != null;
        if (this.eanProdottoWrapper != null) {
            this.eanProdottoWrapper.setVisibility(compactPhase2 ? View.GONE : View.VISIBLE);
        }
        if (this.descrizioneView != null) {
            this.descrizioneView.setVisibility(compactPhase2 ? View.GONE : View.VISIBLE);
        }
        if (this.ubiHintText != null) {
            this.ubiHintText.setVisibility(compactPhase2 ? View.GONE : View.VISIBLE);
        }
        if (this.txtPendingUbicazioni != null) {
            this.txtPendingUbicazioni.setVisibility(imeOpen ? View.GONE : View.VISIBLE);
        }
        if (compactPhase2 && this.ubiScroll != null && this.cardStep2 != null) {
            this.ubiScroll.post(new Runnable() {
                @Override
                public void run() {
                    if (UbicazioneActivity.this.ubiScroll != null && UbicazioneActivity.this.cardStep2 != null) {
                        UbicazioneActivity.this.ubiScroll.smoothScrollTo(0, UbicazioneActivity.this.cardStep2.getBottom());
                    }
                }
            });
        }
    }

    private void focusField(final EditText target, final boolean hideKeyboard) {
        if (target == null || !target.isEnabled()) {
            return;
        }
        target.setFocusable(true);
        target.setFocusableInTouchMode(true);
        target.requestFocus();
        target.post(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed() || !target.isEnabled()) {
                    return;
                }
                target.requestFocus();
                int len = target.getText() != null ? target.getText().length() : 0;
                target.setSelection(len);
                if (hideKeyboard || !UbicazioneActivity.this.keyboardVisible) {
                    Utils.hideSoftKeyboard(target);
                }
            }
        });
    }

    private void focusActiveField(boolean hideKeyboard) {
        if (this.currentProduct != null) {
            focusField(this.eanUbicazione, hideKeyboard);
        } else {
            focusField(this.eanProdotto, hideKeyboard);
        }
    }

    private void enterPhase1WaitProduct() {
        this.currentProduct = null;
        this.isSaving = false;

        // Step 1 attivo
        this.cardStep1.setBackgroundResource(R.drawable.bg_ubi_card_active);
        this.step1Badge.setText("1");
        this.step1Badge.setBackgroundResource(R.drawable.bg_ubi_step_badge_active);
        this.step1FocusPill.setVisibility(View.VISIBLE);
        this.btnCambiaProdotto.setVisibility(View.GONE);

        this.eanProdotto.setEnabled(true);
        this.eanProdotto.setFocusable(true);
        this.eanProdotto.setFocusableInTouchMode(true);
        if (this.eanProdottoWrapper != null) {
            this.eanProdottoWrapper.setVisibility(View.VISIBLE);
        }
        if (this.descrizioneView != null) {
            this.descrizioneView.setVisibility(View.VISIBLE);
        }
        if (this.ubiHintText != null) {
            this.ubiHintText.setVisibility(View.VISIBLE);
        }
        if (this.txtPendingUbicazioni != null) {
            this.txtPendingUbicazioni.setVisibility(View.VISIBLE);
        }
        this.isImeOpen = false;
        configureInputMode(this.eanProdotto);
        this.eanProdotto.setBackgroundResource(R.drawable.bg_ubi_input_active);
        this.eanProdotto.setTextColor(Color.parseColor("#0F172A"));
        setProductTextSafe("");
        this.eanClearButton.setVisibility(View.GONE);
        this.eanInfo.setVisibility(View.GONE);

        // Step 2 disabilitato finché non viene agganciato un prodotto
        this.cardStep2.setBackgroundResource(R.drawable.bg_ubi_card_idle);
        this.cardStep2.setAlpha(0.55f);
        this.step2Badge.setBackgroundResource(R.drawable.bg_ubi_step_badge_muted);
        this.step2FocusPill.setVisibility(View.GONE);

        this.eanUbicazione.setEnabled(false);
        this.eanUbicazione.setFocusable(false);
        this.eanUbicazione.setFocusableInTouchMode(false);
        this.eanUbicazione.setBackgroundResource(R.drawable.bg_ubi_input_readonly);
        this.eanUbicazione.setHint("Disponibile dopo la lettura articolo");
        setLocationTextSafe("");
        hideLocationError();
        this.ubiHintText.setText("Scansiona prima il prodotto per abilitare l'ubicazione.");

        updateAssignButtonState();
        focusField(this.eanProdotto, true);
    }

    private void enterPhase2WaitLocation(JSONObject prod, String scannedCode) {
        this.currentProduct = prod;

        // Step 1 bloccato in sola lettura (impedisce al focus di tornare qui!)
        this.cardStep1.setBackgroundResource(R.drawable.bg_ubi_card_idle);
        this.step1Badge.setText("✓");
        this.step1Badge.setBackgroundResource(R.drawable.bg_ubi_step_badge_done);
        this.step1FocusPill.setVisibility(View.GONE);
        this.btnCambiaProdotto.setVisibility(View.VISIBLE);

        this.eanProdotto.setEnabled(false);
        this.eanProdotto.setFocusable(false);
        this.eanProdotto.setFocusableInTouchMode(false);
        this.eanProdotto.setBackgroundResource(R.drawable.bg_ubi_input_readonly);
        this.eanProdotto.setTextColor(Color.parseColor("#475569"));
        String displayEan = !TextUtils.isEmpty(scannedCode)
                ? ("EAN: " + scannedCode)
                : ("COD: " + prod.optString("pid", ""));
        setProductTextSafe(displayEan);
        this.eanClearButton.setVisibility(View.GONE);

        bindProductInfo(prod);
        this.eanInfo.setVisibility(View.VISIBLE);

        // Step 2 attivo con focus bloccato
        this.cardStep2.setBackgroundResource(R.drawable.bg_ubi_card_active);
        this.cardStep2.setAlpha(1.0f);
        this.step2Badge.setBackgroundResource(R.drawable.bg_ubi_step_badge_active);
        this.step2FocusPill.setVisibility(View.VISIBLE);

        this.eanUbicazione.setEnabled(true);
        this.eanUbicazione.setFocusable(true);
        this.eanUbicazione.setFocusableInTouchMode(true);
        configureInputMode(this.eanUbicazione);
        this.eanUbicazione.setBackgroundResource(R.drawable.bg_ubi_input_active);
        this.eanUbicazione.setHint("Scansiona o digita ubicazione");
        setLocationTextSafe("");
        hideLocationError();
        this.ubiHintText.setText("Focus bloccato qui fino al click su \"Assegna Ubicazione\".");

        updateAssignButtonState();
        focusField(this.eanUbicazione, true);
    }

    private void bindProductInfo(JSONObject prod) {
        String pid = prod.optString("pid", "").trim();
        String pde = prod.optString("pde", "").trim();
        String pub = prod.optString("pub", "").trim();
        String pqtRaw = prod.optString("pqt", "0").trim().replace(',', '.');

        // 1. Ubicazione Attuale (Hero)
        if (!pub.isEmpty() && !"null".equalsIgnoreCase(pub)) {
            this.ubiHeroBox.setBackgroundResource(R.drawable.bg_ubi_hero_current);
            this.ubiHeroLabel.setTextColor(Color.parseColor("#BAE6FD"));
            this.ultimaUbicazioneView.setTextColor(Color.WHITE);
            this.ultimaUbicazioneView.setText(pub);
        } else {
            this.ubiHeroBox.setBackgroundResource(R.drawable.bg_ubi_hero_empty);
            this.ubiHeroLabel.setTextColor(Color.parseColor("#B45309"));
            this.ultimaUbicazioneView.setTextColor(Color.parseColor("#92400E"));
            this.ultimaUbicazioneView.setText("Nessuna");
        }

        // 2. Disponibilità a magazzino (pqt)
        float dispFloat = Utils.isFloat(pqtRaw) ? Utils.floatRound(Float.parseFloat(pqtRaw), 3) : 0.0f;
        this.ubiDispVal.setText(Utils.formatQuantity(dispFloat));
        if (dispFloat > 0.0f) {
            this.ubiDispBox.setBackgroundResource(R.drawable.bg_ubi_disp_ok);
            this.ubiDispLabel.setTextColor(Color.parseColor("#047857"));
            this.ubiDispVal.setTextColor(Color.parseColor("#065F46"));
            this.ubiDispUnit.setTextColor(Color.parseColor("#059669"));
        } else {
            this.ubiDispBox.setBackgroundResource(R.drawable.bg_ubi_disp_zero);
            this.ubiDispLabel.setTextColor(Color.parseColor("#B45309"));
            this.ubiDispVal.setTextColor(Color.parseColor("#B45309"));
            this.ubiDispUnit.setTextColor(Color.parseColor("#D97706"));
        }

        // 3. Codice + Nome prodotto compatto per riscontro
        StringBuilder html = new StringBuilder();
        if (!pid.isEmpty()) {
            html.append("<b>").append(TextUtils.htmlEncode(pid)).append("</b>");
            if (!pde.isEmpty()) {
                html.append("  ");
            }
        }
        if (!pde.isEmpty()) {
            html.append(TextUtils.htmlEncode(pde));
        }
        this.descrizioneView.setText(Html.fromHtml(html.toString()));
    }

    private void updatePendingCounter(int count) {
        if (this.txtPendingUbicazioni == null) {
            return;
        }
        if (count <= 0) {
            this.txtPendingUbicazioni.setText("Nessuna ubicazione in attesa di sincronizzazione");
        } else if (count == 1) {
            this.txtPendingUbicazioni.setText(Html.fromHtml("<font color='#00647b'><b>1</b></font> nuova ubicazione pronta per la sincronizzazione"));
        } else {
            this.txtPendingUbicazioni.setText(Html.fromHtml("<font color='#00647b'><b>" + count + "</b></font> nuove ubicazioni pronte per la sincronizzazione"));
        }
    }

    private void updateLocationClearButton() {
        if (this.ubiClearButton == null) {
            return;
        }
        boolean hasText = this.currentProduct != null
                && this.eanUbicazione.getText() != null
                && this.eanUbicazione.getText().length() > 0;
        this.ubiClearButton.setVisibility(hasText ? View.VISIBLE : View.GONE);
    }

    private void updateAssignButtonState() {
        if (this.btnAssegna == null) {
            return;
        }
        String ubi = this.eanUbicazione != null
                ? Utils.sanitizeBarcode(this.eanUbicazione.getText().toString())
                : "";
        boolean enabled = !this.isSaving && this.currentProduct != null && !ubi.isEmpty();
        this.btnAssegna.setEnabled(enabled);
        this.btnAssegna.setBackgroundResource(enabled
                ? R.drawable.bg_ubi_btn_assign_enabled
                : R.drawable.bg_ubi_btn_assign_disabled);
        this.btnAssegna.setTextColor(enabled ? Color.WHITE : Color.parseColor("#64748B"));
    }

    private void showLocationError(String message) {
        this.ubiErrorBanner.setText("⚠ " + message);
        this.ubiErrorBanner.setVisibility(View.VISIBLE);
        this.eanUbicazione.setBackgroundResource(R.drawable.bg_ubi_input_error);
        this.ubiHintText.setText("Campo svuotato: il focus resta pronto qui per la nuova lettura.");
    }

    private void hideLocationError() {
        if (this.ubiErrorBanner != null) {
            this.ubiErrorBanner.setVisibility(View.GONE);
        }
        if (this.currentProduct != null && this.eanUbicazione != null) {
            this.eanUbicazione.setBackgroundResource(R.drawable.bg_ubi_input_active);
        }
    }

    private static boolean containsLetter(String value) {
        if (value == null) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isLetter(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesCurrentProductCode(String candidate) {
        if (this.currentProduct == null || TextUtils.isEmpty(candidate)) {
            return false;
        }
        String pid = Utils.sanitizeBarcode(this.currentProduct.optString("pid", ""));
        if (!pid.isEmpty() && pid.equalsIgnoreCase(candidate)) {
            return true;
        }
        JSONArray codes = this.currentProduct.optJSONArray("codes");
        if (codes != null) {
            for (int i = 0; i < codes.length(); i++) {
                String c = Utils.sanitizeBarcode(codes.optString(i, ""));
                if (!c.isEmpty() && c.equalsIgnoreCase(candidate)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Protezione Anti-EAN per il campo ubicazione:
     * 1) blocca qualsiasi codice prodotto o barcode EAN presente in anagrafica (o sull'articolo corrente);
     * 2) blocca qualsiasi valore puramente numerico / privo di lettere (le ubicazioni sono sempre alfanumeriche).
     * Restituisce null se valido, oppure il messaggio di errore da mostrare.
     */
    private String validateLocationAntiEan(String rawValue) {
        String clean = Utils.sanitizeBarcode(rawValue);
        if (clean.isEmpty()) {
            return null;
        }
        if (matchesCurrentProductCode(clean) || this.prodotti.getProdottoByEAN(clean) != null) {
            return "Codice prodotto rilevato (" + clean + ")!\nScansiona o inserisci l'ubicazione dello scaffale.";
        }
        if (!containsLetter(clean)) {
            return "Codice numerico non valido (" + clean + ")!\nLe ubicazioni devono essere alfanumeriche (es. M1-I-04-02).";
        }
        return null;
    }

    private boolean validateAndHandleLocationScan() {
        String clean = Utils.sanitizeBarcode(this.eanUbicazione.getText().toString());
        if (clean.isEmpty()) {
            return false;
        }
        String error = validateLocationAntiEan(clean);
        if (error != null) {
            playScanErrorFeedback();
            setLocationTextSafe("");
            showLocationError(error);
            focusField(this.eanUbicazione, true);
            return false;
        }
        hideLocationError();
        if (!clean.equals(this.eanUbicazione.getText().toString())) {
            setLocationTextSafe(clean);
        } else {
            updateLocationClearButton();
            updateAssignButtonState();
        }
        this.ubiHintText.setText("Verifica l'ubicazione e premi \"Assegna Ubicazione\" per salvare.");
        focusField(this.eanUbicazione, true);
        return true;
    }

    private void triggerProductSearch() {
        if (this.currentProduct != null) {
            return;
        }
        String ean = Utils.sanitizeBarcode(this.eanProdotto.getText().toString());
        if (!ean.isEmpty()) {
            new CercaProdotto().execute(ean);
        }
    }

    private void triggerAssignLocation() {
        if (this.isSaving || this.currentProduct == null) {
            return;
        }
        String cleanUbi = Utils.sanitizeBarcode(this.eanUbicazione.getText().toString());
        if (cleanUbi.isEmpty()) {
            Utils.showToast(this, getString(R.string.errore_inserisci_ubicazione));
            playScanErrorFeedback();
            focusField(this.eanUbicazione, true);
            return;
        }
        String antiEanError = validateLocationAntiEan(cleanUbi);
        if (antiEanError != null) {
            playScanErrorFeedback();
            setLocationTextSafe("");
            showLocationError(antiEanError);
            focusField(this.eanUbicazione, true);
            return;
        }
        String pid = this.currentProduct.optString("pid", "").trim();
        if (pid.isEmpty()) {
            Utils.showToast(this, getString(R.string.errore_prodotto_non_trovato));
            playScanErrorFeedback();
            enterPhase1WaitProduct();
            return;
        }
        hideLocationError();
        Utils.hideSoftKeyboard(this.eanUbicazione);
        new SalvaUbicazione().execute(pid, cleanUbi);
    }

    private static boolean isTouchInsideView(View view, float rawX, float rawY) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return false;
        }
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        return rawX >= loc[0] && rawX <= loc[0] + view.getWidth()
                && rawY >= loc[1] && rawY <= loc[1] + view.getHeight();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ubicazione);
        setSupportActionBar((Toolbar) findViewById(R.id.toolbar));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(R.string.assegna_ubicazione);
        }

        this.sharedPref = new SharedPref(this);
        this.keyboardVisible = this.sharedPref.isKeyboardVisible();
        this.prodotti = new Prodotto(this.sharedPref);
        this.ubicazioniTemporanee = new UbicazioneTemporanea(this.sharedPref);

        this.ubiScroll = (ScrollView) findViewById(R.id.ubi_scroll);
        this.eanProdottoWrapper = findViewById(R.id.ean_prodotto_wrapper);
        this.cardStep1 = (LinearLayout) findViewById(R.id.card_step1);
        this.step1Badge = (TextView) findViewById(R.id.step1_badge);
        this.step1FocusPill = (TextView) findViewById(R.id.step1_focus_pill);
        this.btnCambiaProdotto = (TextView) findViewById(R.id.btn_cambia_prodotto);
        this.eanProdotto = (EditText) findViewById(R.id.ean_prodotto);
        this.eanClearButton = (ImageView) findViewById(R.id.ean_clear_button);
        this.progress = (ProgressBar) findViewById(R.id.progress);

        this.eanInfo = (LinearLayout) findViewById(R.id.ean_info);
        this.ubiHeroBox = (LinearLayout) findViewById(R.id.ubi_hero_box);
        this.ubiHeroLabel = (TextView) findViewById(R.id.ubi_hero_label);
        this.ultimaUbicazioneView = (TextView) findViewById(R.id.ultima_ubicazione);
        this.ubiDispBox = (LinearLayout) findViewById(R.id.ubi_disp_box);
        this.ubiDispLabel = (TextView) findViewById(R.id.ubi_disp_label);
        this.ubiDispVal = (TextView) findViewById(R.id.ubi_disp_val);
        this.ubiDispUnit = (TextView) findViewById(R.id.ubi_disp_unit);
        this.descrizioneView = (TextView) findViewById(R.id.descrizione);

        this.cardStep2 = (LinearLayout) findViewById(R.id.card_step2);
        this.step2Badge = (TextView) findViewById(R.id.step2_badge);
        this.step2FocusPill = (TextView) findViewById(R.id.step2_focus_pill);
        this.eanUbicazione = (EditText) findViewById(R.id.ean_ubicazione);
        this.ubiClearButton = (ImageView) findViewById(R.id.ubi_clear_button);
        this.ubiErrorBanner = (TextView) findViewById(R.id.ubi_error_banner);
        this.ubiHintText = (TextView) findViewById(R.id.ubi_hint_text);

        this.btnAssegna = (Button) findViewById(R.id.btn_assegna);
        this.txtPendingUbicazioni = (TextView) findViewById(R.id.txt_pending_ubicazioni);

        // Apertura tastiera SOLO su tocco esplicito del campo attivo (mai automatica al cambio focus)
        this.eanProdotto.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (UbicazioneActivity.this.currentProduct == null) {
                    showSoftKeyboardOnTap(UbicazioneActivity.this.eanProdotto);
                }
            }
        });
        this.eanUbicazione.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (UbicazioneActivity.this.currentProduct != null) {
                    showSoftKeyboardOnTap(UbicazioneActivity.this.eanUbicazione);
                }
            }
        });

        // Rileva apertura/chiusura tastiera virtuale per compattare temporaneamente Step 1 e auto-scrollare
        final View rootDecor = getWindow() != null ? getWindow().getDecorView() : null;
        if (rootDecor != null) {
            rootDecor.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Rect r = new Rect();
                    rootDecor.getWindowVisibleDisplayFrame(r);
                    int screenHeight = rootDecor.getRootView().getHeight();
                    int keypadHeight = screenHeight - r.bottom;
                    boolean imeNowOpen = keypadHeight > screenHeight * 0.18f;
                    applyKeyboardCompactLayout(imeNowOpen);
                }
            });
        }

        // Listener Step 1: EAN Prodotto
        this.eanProdotto.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (Utils.isScanActionKey(keyCode, event)) {
                    triggerProductSearch();
                    return true;
                }
                return false;
            }
        });
        this.eanProdotto.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH
                        || actionId == EditorInfo.IME_ACTION_DONE
                        || actionId == EditorInfo.IME_ACTION_NEXT
                        || actionId == EditorInfo.IME_NULL) {
                    triggerProductSearch();
                    return true;
                }
                return false;
            }
        });
        this.eanProdotto.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (UbicazioneActivity.this.isUpdatingProductText || UbicazioneActivity.this.currentProduct != null) {
                    return;
                }
                if (start > 0 && count > 1) {
                    UbicazioneActivity.this.pendingProductReplacement = s.subSequence(start, start + count).toString();
                    UbicazioneActivity.this.isProductTextPasted = true;
                    return;
                }
                if (before == 0 && count > 1) {
                    UbicazioneActivity.this.isProductTextPasted = true;
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (UbicazioneActivity.this.isUpdatingProductText || UbicazioneActivity.this.currentProduct != null) {
                    return;
                }
                if (UbicazioneActivity.this.pendingProductReplacement != null) {
                    String replacement = UbicazioneActivity.this.pendingProductReplacement;
                    UbicazioneActivity.this.pendingProductReplacement = null;
                    setProductTextSafe(replacement);
                }
                UbicazioneActivity.this.eanClearButton.setVisibility(
                        UbicazioneActivity.this.eanProdotto.getText().length() > 0 ? View.VISIBLE : View.GONE);
                if (UbicazioneActivity.this.isProductTextPasted) {
                    UbicazioneActivity.this.isProductTextPasted = false;
                    triggerProductSearch();
                }
            }
        });

        this.eanClearButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setProductTextSafe("");
                UbicazioneActivity.this.eanClearButton.setVisibility(View.GONE);
                focusField(UbicazioneActivity.this.eanProdotto, false);
            }
        });

        this.btnCambiaProdotto.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                enterPhase1WaitProduct();
            }
        });

        // Listener Step 2: Nuova Ubicazione (MAI autosave: valida anti-EAN e attende tap su Assegna!)
        this.eanUbicazione.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (Utils.isScanActionKey(keyCode, event)) {
                    validateAndHandleLocationScan();
                    return true;
                }
                return false;
            }
        });
        this.eanUbicazione.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE
                        || actionId == EditorInfo.IME_ACTION_GO
                        || actionId == EditorInfo.IME_ACTION_NEXT
                        || actionId == EditorInfo.IME_NULL) {
                    validateAndHandleLocationScan();
                    return true;
                }
                return false;
            }
        });
        this.eanUbicazione.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (UbicazioneActivity.this.isUpdatingLocationText || UbicazioneActivity.this.currentProduct == null) {
                    return;
                }
                if (start > 0 && count > 1) {
                    // Nuova scansione su campo già popolato: sostituisce il valore precedente
                    UbicazioneActivity.this.pendingLocationReplacement = s.subSequence(start, start + count).toString();
                    UbicazioneActivity.this.isLocationTextPasted = true;
                    return;
                }
                if (before == 0 && count > 1) {
                    UbicazioneActivity.this.isLocationTextPasted = true;
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (UbicazioneActivity.this.isUpdatingLocationText || UbicazioneActivity.this.currentProduct == null) {
                    return;
                }
                if (UbicazioneActivity.this.pendingLocationReplacement != null) {
                    String replacement = UbicazioneActivity.this.pendingLocationReplacement;
                    UbicazioneActivity.this.pendingLocationReplacement = null;
                    setLocationTextSafe(replacement);
                }
                if (UbicazioneActivity.this.eanUbicazione.getText().length() > 0
                        && UbicazioneActivity.this.ubiErrorBanner.getVisibility() == View.VISIBLE) {
                    hideLocationError();
                }
                updateLocationClearButton();
                updateAssignButtonState();
                if (UbicazioneActivity.this.isLocationTextPasted) {
                    UbicazioneActivity.this.isLocationTextPasted = false;
                    validateAndHandleLocationScan();
                }
            }
        });

        this.ubiClearButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setLocationTextSafe("");
                hideLocationError();
                UbicazioneActivity.this.ubiHintText.setText("Focus bloccato qui fino al click su \"Assegna Ubicazione\".");
                focusField(UbicazioneActivity.this.eanUbicazione, false);
            }
        });

        this.btnAssegna.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                triggerAssignLocation();
            }
        });

        enterPhase1WaitProduct();
        new PreloadCatalog().execute();
    }

    @Override
    protected void onResume() {
        super.onResume();
        focusActiveField(true);
    }

    /**
     * A differenza delle altre schermate, qui toccare fuori dall'EditText attivo
     * nasconde SOLO la tastiera virtuale SENZA mai chiamare clearFocus(), così
     * Android non rimbalza mai il focus indietro sul primo campo!
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev != null && ev.getAction() == MotionEvent.ACTION_DOWN) {
            final EditText activeField = this.currentProduct != null ? this.eanUbicazione : this.eanProdotto;
            if (!isTouchInsideView(activeField, ev.getRawX(), ev.getRawY())) {
                Utils.hideSoftKeyboard(activeField);
                if (activeField != null && activeField.isEnabled()) {
                    activeField.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing() && !isDestroyed()
                                    && activeField.isEnabled()
                                    && !activeField.hasFocus()) {
                                activeField.requestFocus();
                            }
                        }
                    });
                }
            }
        }
        return super.dispatchTouchEvent(ev);
    }
}
