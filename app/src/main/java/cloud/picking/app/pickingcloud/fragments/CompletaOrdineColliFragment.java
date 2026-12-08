package cloud.picking.app.pickingcloud.fragments;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.AsyncTask;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import cloud.picking.app.pickingcloud.model.Collo;
import cloud.picking.app.pickingcloud.model.Ordine;

public class CompletaOrdineColliFragment extends Fragment {
    public static final String TAG = "CompletaOrdineColli";
    private Button aggiungiColloBtn;
    private EditText altezzaEditText;
    private Context c;
    private Button chiudiOrdineBtn;
    private JSONArray colli = new JSONArray();
    private Collo collo;
    private View addCard;
    private View noteCard;
    private LinearLayout colliListContainer;
    private TextView colliEmptyView;
    private TextView colliHintText;
    private EditText larghezzaEditText;
    private EditText noteEditText;
    private JSONObject ordine;
    private EditText pesoEditText;
    private PickingActivity pickingActivity;
    private EditText profonditaEditText;
    private View summaryBox;
    private TextView summaryTitle;
    private TextView summarySub;
    private TextView summaryPct;
    private TextView btnCopiaUltimoCollo;
    private SharedPref sharedPref;

    private class CaricaColli extends AsyncTask<Void, Void, Void> {
        private CaricaColli() {
        }

        @Override
        protected Void doInBackground(Void... voids) {
            CompletaOrdineColliFragment.this.colli = new JSONArray();
            try {
                CompletaOrdineColliFragment.this.collo.load();
                JSONObject allColli = CompletaOrdineColliFragment.this.collo.get();
                String orderId = CompletaOrdineColliFragment.this.getOrderId();
                if (!orderId.isEmpty() && allColli.has(orderId)) {
                    CompletaOrdineColliFragment.this.colli = allColli.getJSONArray(orderId);
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
            return null;
        }

        @Override
        protected void onPostExecute(Void aVoid) {
            super.onPostExecute(aVoid);
            CompletaOrdineColliFragment.this.renderColliList();
            CompletaOrdineColliFragment.this.updateColliSummary();
        }
    }

    private class SalvaColli extends AsyncTask<JSONArray, Void, Boolean> {
        private SalvaColli() {
        }

        @Override
        protected Boolean doInBackground(JSONArray... params) {
            String orderId = CompletaOrdineColliFragment.this.getOrderId();
            if (!orderId.isEmpty()) {
                boolean savedColli = CompletaOrdineColliFragment.this.collo.save(orderId, params[0]);
                if (savedColli) {
                    new Ordine(CompletaOrdineColliFragment.this.sharedPref)
                            .aggiornaNumeroColli(orderId, String.valueOf(params[0].length()));
                }
                return savedColli;
            }
            return false;
        }

        @Override
        protected void onPostExecute(Boolean result) {
            super.onPostExecute(result);
            if (!Boolean.TRUE.equals(result)) {
                Utils.showToast(CompletaOrdineColliFragment.this.c, "Errore durante il salvataggio dei colli");
            }
        }
    }

    private void applyCardBg(View view, int bgColor, int strokeColor, float radiusDp) {
        if (view == null || this.c == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(density * radiusDp);
        if (strokeColor != 0) {
            bg.setStroke(Math.max(1, (int) density), strokeColor);
        }
        view.setBackground(bg);
    }

    private void renderColliList() {
        if (this.colliListContainer == null || this.c == null || !isAdded()) {
            return;
        }
        this.colliListContainer.removeAllViews();
        int count = this.colli != null ? this.colli.length() : 0;

        if (this.colliEmptyView != null) {
            this.colliEmptyView.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        }
        if (this.colliHintText != null) {
            this.colliHintText.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        }
        if (count == 0) {
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < count; i++) {
            JSONObject item = this.colli.optJSONObject(i);
            if (item == null) {
                continue;
            }
            final int position = i;
            String l = item.optString("larghezza", "0");
            String p = item.optString("profondita", "0");
            String a = item.optString("altezza", "0");
            String pesoRaw = item.optString("peso", "0").replace(',', '.');
            String pesoFormatted = Utils.isFloat(pesoRaw)
                    ? Utils.formatQuantity(Float.parseFloat(pesoRaw))
                    : pesoRaw;

            LinearLayout row = new LinearLayout(this.c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            row.setFocusable(true);
            int padH = (int) (density * 12f);
            int padV = (int) (density * 10f);
            row.setPadding(padH, padV, padH, padV);
            applyCardBg(row, Color.WHITE, Color.parseColor("#E2E8F0"), 10f);

            // Badge numero progressivo collo
            TextView numBadge = new TextView(this.c);
            numBadge.setText(String.valueOf(position + 1));
            numBadge.setTextSize(12f);
            numBadge.setTypeface(null, Typeface.BOLD);
            numBadge.setTextColor(Color.parseColor("#00647b"));
            numBadge.setGravity(Gravity.CENTER);
            int badgeSize = (int) (density * 26f);
            LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(badgeSize, badgeSize);
            badgeLp.setMarginEnd((int) (density * 10f));
            numBadge.setLayoutParams(badgeLp);
            applyCardBg(numBadge, Color.parseColor("#ECFEFF"), Color.parseColor("#A5F3FC"), 13f);
            row.addView(numBadge);

            // Dimensioni L × P × A cm
            TextView dimsView = new TextView(this.c);
            dimsView.setText(l + " × " + p + " × " + a + " cm");
            dimsView.setTextSize(13f);
            dimsView.setTypeface(null, Typeface.BOLD);
            dimsView.setTextColor(Color.parseColor("#1E293B"));
            LinearLayout.LayoutParams dimsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
            dimsView.setLayoutParams(dimsLp);
            row.addView(dimsView);

            // Pillola Peso (kg)
            TextView pesoView = new TextView(this.c);
            pesoView.setText(pesoFormatted + " kg");
            pesoView.setTextSize(12f);
            pesoView.setTypeface(null, Typeface.BOLD);
            pesoView.setTextColor(Color.parseColor("#0F172A"));
            pesoView.setPadding((int) (density * 8f), (int) (density * 4f), (int) (density * 8f), (int) (density * 4f));
            LinearLayout.LayoutParams pesoLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pesoLp.setMarginEnd((int) (density * 10f));
            pesoView.setLayoutParams(pesoLp);
            applyCardBg(pesoView, Color.parseColor("#F1F5F9"), 0, 6f);
            row.addView(pesoView);

            // Indicatore elimina (con conferma obbligatoria al tap)
            TextView delIcon = new TextView(this.c);
            delIcon.setText("✕");
            delIcon.setTextSize(14f);
            delIcon.setTypeface(null, Typeface.BOLD);
            delIcon.setTextColor(Color.parseColor("#DC2626"));
            row.addView(delIcon);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    CompletaOrdineColliFragment.this.confirmDeleteCollo(position);
                }
            });

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                rowLp.topMargin = (int) (density * 6f);
            }
            row.setLayoutParams(rowLp);
            this.colliListContainer.addView(row);
        }
    }

    private void confirmDeleteCollo(final int position) {
        if (this.colli == null || position < 0 || position >= this.colli.length()) {
            return;
        }
        new AlertDialog.Builder(this.c)
                .setTitle(R.string.conferma)
                .setMessage("Eliminare il Collo n." + (position + 1) + "?")
                .setNegativeButton(android.R.string.no, null)
                .setPositiveButton(android.R.string.yes, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        CompletaOrdineColliFragment.this.colli.remove(position);
                        CompletaOrdineColliFragment.this.renderColliList();
                        CompletaOrdineColliFragment.this.updateColliSummary();
                        new SalvaColli().execute(CompletaOrdineColliFragment.this.colli);
                    }
                })
                .create()
                .show();
    }

    private void aggiungiCollo(String larghezza, String altezza, String profondita, float pesoFloat) {
        JSONObject newCollo = new JSONObject();
        try {
            newCollo.put("larghezza", larghezza);
            newCollo.put("altezza", altezza);
            newCollo.put("profondita", profondita);
            newCollo.put("peso", String.valueOf(pesoFloat));
        } catch (JSONException e) {
            e.printStackTrace();
        }
        this.colli.put(newCollo);
        renderColliList();
        updateColliSummary();
        new SalvaColli().execute(this.colli);

        this.larghezzaEditText.getText().clear();
        this.altezzaEditText.getText().clear();
        this.profonditaEditText.getText().clear();
        this.pesoEditText.getText().clear();
        this.larghezzaEditText.requestFocus();
        this.larghezzaEditText.post(new Runnable() {
            @Override
            public void run() {
                CompletaOrdineColliFragment.this.larghezzaEditText.requestFocus();
            }
        });
    }

    private String getOrderId() {
        if (this.ordine == null) {
            return "";
        }
        return this.ordine.has("ido")
                ? this.ordine.optString("ido", "")
                : this.ordine.optString("IdOrdine", "");
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        this.c = getContext();
        this.sharedPref = new SharedPref(this.c);
        this.collo = new Collo(this.sharedPref);
        this.pickingActivity = (PickingActivity) getActivity();
        this.ordine = new Ordine(this.sharedPref).load().getById(this.pickingActivity.getIdOrdini().get(0));

        View view = inflater.inflate(R.layout.fragment_completa_ordine_colli, container, false);
        this.summaryBox = view.findViewById(R.id.completa_summary_box);
        this.summaryTitle = (TextView) view.findViewById(R.id.completa_summary_title);
        this.summarySub = (TextView) view.findViewById(R.id.completa_summary_sub);
        this.summaryPct = (TextView) view.findViewById(R.id.completa_summary_pct);
        this.addCard = view.findViewById(R.id.colli_add_card);
        this.noteCard = view.findViewById(R.id.colli_note_card);
        this.colliListContainer = (LinearLayout) view.findViewById(R.id.colli_list_container);
        this.colliEmptyView = (TextView) view.findViewById(R.id.colli_empty_view);
        this.colliHintText = (TextView) view.findViewById(R.id.colli_hint_text);
        this.btnCopiaUltimoCollo = (TextView) view.findViewById(R.id.btn_copia_ultimo_collo);
        this.chiudiOrdineBtn = (Button) view.findViewById(R.id.btn_colli_chiudi);
        this.larghezzaEditText = (EditText) view.findViewById(R.id.collo_larghezza);
        this.altezzaEditText = (EditText) view.findViewById(R.id.collo_altezza);
        this.profonditaEditText = (EditText) view.findViewById(R.id.collo_profondita);
        this.pesoEditText = (EditText) view.findViewById(R.id.collo_peso);
        this.aggiungiColloBtn = (Button) view.findViewById(R.id.btn_aggiungi_collo);
        this.noteEditText = (EditText) view.findViewById(R.id.ordine_note);

        int cardBorder = Color.parseColor("#E2E8F0");
        applyCardBg(this.addCard, Color.WHITE, cardBorder, 10f);
        applyCardBg(this.noteCard, Color.WHITE, cardBorder, 10f);
        applyCardBg(this.colliEmptyView, Color.WHITE, Color.parseColor("#CBD5E1"), 10f);
        applyCardBg(this.aggiungiColloBtn, Color.parseColor("#059669"), 0, 10f);

        if (this.btnCopiaUltimoCollo != null) {
            this.btnCopiaUltimoCollo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (CompletaOrdineColliFragment.this.colli != null && CompletaOrdineColliFragment.this.colli.length() > 0) {
                        JSONObject last = CompletaOrdineColliFragment.this.colli.optJSONObject(
                                CompletaOrdineColliFragment.this.colli.length() - 1);
                        if (last != null) {
                            CompletaOrdineColliFragment.this.larghezzaEditText.setText(last.optString("larghezza", ""));
                            CompletaOrdineColliFragment.this.altezzaEditText.setText(last.optString("altezza", ""));
                            CompletaOrdineColliFragment.this.profonditaEditText.setText(last.optString("profondita", ""));
                            CompletaOrdineColliFragment.this.pesoEditText.setText(last.optString("peso", ""));
                            CompletaOrdineColliFragment.this.pesoEditText.requestFocus();
                            CompletaOrdineColliFragment.this.pesoEditText.selectAll();
                        }
                    }
                }
            });
        }

        try {
            if (this.ordine != null) {
                this.noteEditText.setText((this.ordine.has("Note") ? this.ordine.optString("Note", "") : this.ordine.optString("ntc", "")).trim());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        this.aggiungiColloBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String larghezza = CompletaOrdineColliFragment.this.larghezzaEditText.getText().toString().trim();
                final String altezza = CompletaOrdineColliFragment.this.altezzaEditText.getText().toString().trim();
                final String profondita = CompletaOrdineColliFragment.this.profonditaEditText.getText().toString().trim();
                String peso = CompletaOrdineColliFragment.this.pesoEditText.getText().toString().trim();

                if (larghezza.isEmpty() || !Utils.isInteger(larghezza) || Integer.parseInt(larghezza) <= 0) {
                    Utils.showToast(CompletaOrdineColliFragment.this.c, "La Larghezza non è valida");
                } else if (profondita.isEmpty() || !Utils.isInteger(profondita) || Integer.parseInt(profondita) <= 0) {
                    Utils.showToast(CompletaOrdineColliFragment.this.c, "La Profondità non è valida");
                } else if (altezza.isEmpty() || !Utils.isInteger(altezza) || Integer.parseInt(altezza) <= 0) {
                    Utils.showToast(CompletaOrdineColliFragment.this.c, "L'Altezza non è valida");
                } else if (peso.isEmpty() || !Utils.isFloat(peso) || Float.parseFloat(peso.replace(',', '.')) <= 0.0f) {
                    Utils.showToast(CompletaOrdineColliFragment.this.c, "Il Peso non è valido");
                } else {
                    final float pesoFloat = Utils.floatRound(Float.parseFloat(peso.replace(',', '.')), 3);
                    float maxPesoWarning = CompletaOrdineColliFragment.this.sharedPref.getMaxPesoColloWarning();
                    if (maxPesoWarning > 0.0f && pesoFloat > maxPesoWarning) {
                        Utils.playErrorTone();
                        new AlertDialog.Builder(CompletaOrdineColliFragment.this.c)
                                .setTitle("Attenzione peso collo")
                                .setMessage("Hai inserito un peso di "
                                        + Utils.formatQuantity(pesoFloat)
                                        + " kg (soglia configurata: "
                                        + Utils.formatQuantity(maxPesoWarning)
                                        + " kg).\nSei sicuro che il peso è corretto?")
                                .setNegativeButton("NO, MODIFICA", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        CompletaOrdineColliFragment.this.pesoEditText.requestFocus();
                                        CompletaOrdineColliFragment.this.pesoEditText.selectAll();
                                    }
                                })
                                .setPositiveButton("SI, CONFERMA", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        CompletaOrdineColliFragment.this.aggiungiCollo(
                                                larghezza, altezza, profondita, pesoFloat);
                                    }
                                })
                                .create()
                                .show();
                    } else {
                        CompletaOrdineColliFragment.this.aggiungiCollo(
                                larghezza, altezza, profondita, pesoFloat);
                    }
                }
            }
        });

        this.chiudiOrdineBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final int numColli = CompletaOrdineColliFragment.this.colli != null
                        ? CompletaOrdineColliFragment.this.colli.length()
                        : 0;
                boolean hasPendingInputs = CompletaOrdineColliFragment.this.hasPendingColloInputs();

                if (hasPendingInputs) {
                    Utils.playErrorTone();
                    if (numColli <= 0) {
                        new AlertDialog.Builder(CompletaOrdineColliFragment.this.c)
                                .setTitle("Collo non aggiunto")
                                .setMessage("Hai compilato i campi di un collo ma non lo hai ancora aggiunto con \"+\".\nAggiungi almeno un collo prima di chiudere l'ordine.")
                                .setNegativeButton("ANNULLA", null)
                                .setPositiveButton("AGGIUNGI COLLO", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        CompletaOrdineColliFragment.this.aggiungiColloBtn.performClick();
                                    }
                                })
                                .create()
                                .show();
                    } else {
                        new AlertDialog.Builder(CompletaOrdineColliFragment.this.c)
                                .setTitle("Collo non aggiunto")
                                .setMessage("Hai compilato i campi di un nuovo collo ma non lo hai aggiunto con \"+\".\nCosa vuoi fare?")
                                .setPositiveButton("AGGIUNGI COLLO", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        CompletaOrdineColliFragment.this.aggiungiColloBtn.performClick();
                                    }
                                })
                                .setNeutralButton("CHIUDI SENZA", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        CompletaOrdineColliFragment.this.pickingActivity.salvaNumColliNote(
                                                String.valueOf(numColli),
                                                CompletaOrdineColliFragment.this.noteEditText.getText().toString());
                                    }
                                })
                                .setNegativeButton("ANNULLA", null)
                                .create()
                                .show();
                    }
                    return;
                }

                if (numColli <= 0) {
                    Utils.playErrorTone();
                    new AlertDialog.Builder(CompletaOrdineColliFragment.this.c)
                            .setTitle("Nessun collo inserito")
                            .setMessage("Per chiudere l'ordine è obbligatorio inserire e aggiungere almeno un collo.")
                            .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    if (CompletaOrdineColliFragment.this.larghezzaEditText != null) {
                                        CompletaOrdineColliFragment.this.larghezzaEditText.requestFocus();
                                    }
                                }
                            })
                            .create()
                            .show();
                    return;
                }

                CompletaOrdineColliFragment.this.pickingActivity.salvaNumColliNote(
                        String.valueOf(numColli),
                        CompletaOrdineColliFragment.this.noteEditText.getText().toString());
            }
        });

        new CaricaColli().execute();
        return view;
    }

    private boolean hasPendingColloInputs() {
        String l = this.larghezzaEditText != null ? this.larghezzaEditText.getText().toString().trim() : "";
        String p = this.profonditaEditText != null ? this.profonditaEditText.getText().toString().trim() : "";
        String a = this.altezzaEditText != null ? this.altezzaEditText.getText().toString().trim() : "";
        String kg = this.pesoEditText != null ? this.pesoEditText.getText().toString().trim() : "";
        return !l.isEmpty() || !p.isEmpty() || !a.isEmpty() || !kg.isEmpty();
    }

    private void updateColliSummary() {
        int numColli = this.colli != null ? this.colli.length() : 0;
        float totalWeight = 0.0f;
        if (this.colli != null) {
            for (int i = 0; i < this.colli.length(); i++) {
                JSONObject cObj = this.colli.optJSONObject(i);
                if (cObj != null) {
                    String pStr = cObj.optString("peso", "0").replace(',', '.');
                    if (Utils.isFloat(pStr)) {
                        totalWeight = Utils.floatRound(totalWeight + Float.parseFloat(pStr), 3);
                    }
                }
            }
        }
        if (this.btnCopiaUltimoCollo != null) {
            this.btnCopiaUltimoCollo.setVisibility(numColli > 0 ? View.VISIBLE : View.GONE);
        }
        if (this.chiudiOrdineBtn != null) {
            String colliLbl = numColli == 1 ? "1 Collo" : (numColli + " Colli");
            this.chiudiOrdineBtn.setText(getString(R.string.chiudi_ordine) + " (" + colliLbl + ")");
        }
        if (this.ordine == null || this.summaryBox == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        JSONArray prd = this.ordine.has("prodotti") ? this.ordine.optJSONArray("prodotti") : this.ordine.optJSONArray("prd");
        int totalRows = prd != null ? prd.length() : 0;
        int completedRows = 0;
        float totalQty = 0.0f;
        float totalScan = 0.0f;
        if (prd != null) {
            for (int i = 0; i < prd.length(); i++) {
                JSONObject r = prd.optJSONObject(i);
                if (r != null) {
                    float q = Utils.floatRound(Float.parseFloat(r.optString("Qty", "0").replace(',', '.')), 3);
                    float s = Utils.floatRound(Float.parseFloat(r.optString("Scannerizzato", "0").replace(',', '.')), 3);
                    totalQty = Utils.floatRound(totalQty + q, 3);
                    totalScan = Utils.floatRound(totalScan + s, 3);
                    if (s >= q && q > 0.0f) {
                        completedRows++;
                    }
                }
            }
        }
        int pct = totalQty > 0.0f ? Math.min(100, (int) Math.floor((totalScan * 100.0d) / totalQty)) : 100;
        boolean allDone = totalRows > 0 && completedRows == totalRows;

        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setCornerRadius(density * 8);
        GradientDrawable pctBg = new GradientDrawable();
        pctBg.setCornerRadius(density * 6);

        if (allDone) {
            boxBg.setColor(Color.parseColor("#ECFDF5"));
            boxBg.setStroke(Math.max(1, (int) density), Color.parseColor("#6EE7B7"));
            pctBg.setColor(Color.parseColor("#059669"));
            this.summaryTitle.setTextColor(Color.parseColor("#064E3B"));
            this.summarySub.setTextColor(Color.parseColor("#047857"));
            this.summaryTitle.setText(completedRows + "/" + totalRows + " righe prelevate ✓");
        } else {
            boxBg.setColor(Color.parseColor("#FFFBEB"));
            boxBg.setStroke(Math.max(1, (int) density), Color.parseColor("#FCD34D"));
            pctBg.setColor(Color.parseColor("#D97706"));
            this.summaryTitle.setTextColor(Color.parseColor("#78350F"));
            this.summarySub.setTextColor(Color.parseColor("#92400E"));
            this.summaryTitle.setText(completedRows + "/" + totalRows + " righe prelevate (Parziale)");
        }
        this.summaryBox.setBackground(boxBg);
        this.summaryPct.setBackground(pctBg);
        this.summaryPct.setText(pct + "%");
        String colliTxt = numColli == 1 ? "1 collo" : (numColli + " colli");
        this.summarySub.setText("Totale: " + colliTxt + " • " + Utils.formatQuantity(totalWeight) + " kg");
    }

    @Override
    public void onStart() {
        super.onStart();
        this.pickingActivity.setActionCompletaOrdineVisibility(false);
        this.pickingActivity.updateHeaderSubtitle("Chiusura e gestione colli");
        if (this.larghezzaEditText != null) {
            this.larghezzaEditText.setFocusableInTouchMode(true);
            this.larghezzaEditText.requestFocus();
            this.larghezzaEditText.post(new Runnable() {
                @Override
                public void run() {
                    if (CompletaOrdineColliFragment.this.larghezzaEditText != null) {
                        CompletaOrdineColliFragment.this.larghezzaEditText.requestFocus();
                    }
                }
            });
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        this.pickingActivity.setActionCompletaOrdineVisibility(true);
    }
}
