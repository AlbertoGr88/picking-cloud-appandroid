package cloud.picking.app.pickingcloud.fragments;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.activity.PickingActivity;
import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.Utils;
import cloud.picking.app.pickingcloud.model.Ordine;

public class CompletaOrdineFragment extends Fragment {
    public static final String TAG = "CompletaOrdine";
    private Context c;
    private Button chiudiOrdineBtn;
    private Button btnColliMinus;
    private Button btnColliPlus;
    private EditText noteEditText;
    private EditText numColliEditText;
    private View summaryBox;
    private TextView summaryTitle;
    private TextView summarySub;
    private TextView summaryPct;
    private JSONObject ordine;
    private PickingActivity pickingActivity;
    private SharedPref sharedPref;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        this.c = getContext();
        this.sharedPref = new SharedPref(this.c);
        this.pickingActivity = (PickingActivity) getActivity();
        this.ordine = new Ordine(this.sharedPref).load().getById(this.pickingActivity.getIdOrdini().get(0));

        View view = inflater.inflate(R.layout.fragment_completa_ordine, container, false);
        this.summaryBox = view.findViewById(R.id.completa_summary_box);
        this.summaryTitle = (TextView) view.findViewById(R.id.completa_summary_title);
        this.summarySub = (TextView) view.findViewById(R.id.completa_summary_sub);
        this.summaryPct = (TextView) view.findViewById(R.id.completa_summary_pct);
        this.btnColliMinus = (Button) view.findViewById(R.id.btn_colli_minus);
        this.btnColliPlus = (Button) view.findViewById(R.id.btn_colli_plus);
        this.numColliEditText = (EditText) view.findViewById(R.id.ordine_numero_colli);
        this.chiudiOrdineBtn = (Button) view.findViewById(R.id.ordine_salva);
        this.noteEditText = (EditText) view.findViewById(R.id.ordine_note);

        bindOrderSummary();

        try {
            if (this.ordine != null) {
                String rawColli = this.ordine.has("NumeroColli")
                        ? this.ordine.optString("NumeroColli", "1")
                        : this.ordine.optString("cll", "1");
                if (rawColli.trim().isEmpty() || "0".equals(rawColli.trim())) {
                    rawColli = "1";
                }
                this.numColliEditText.setText(rawColli.trim());
                String rawNote = this.ordine.has("Note")
                        ? this.ordine.optString("Note", "")
                        : this.ordine.optString("ntc", "");
                this.noteEditText.setText(rawNote.trim());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (this.btnColliMinus != null) {
            this.btnColliMinus.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    CompletaOrdineFragment.this.adjustColliCount(-1);
                }
            });
        }
        if (this.btnColliPlus != null) {
            this.btnColliPlus.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    CompletaOrdineFragment.this.adjustColliCount(1);
                }
            });
        }

        this.chiudiOrdineBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String numColli = CompletaOrdineFragment.this.numColliEditText.getText().toString().trim();
                if (!Utils.isInteger(numColli) || Integer.parseInt(numColli) < 0) {
                    Utils.showToast(CompletaOrdineFragment.this.c, "Il numero dei colli inserito non è valido.");
                    return;
                }
                String note = CompletaOrdineFragment.this.noteEditText.getText().toString();
                CompletaOrdineFragment.this.pickingActivity.salvaNumColliNote(numColli, note);
            }
        });
        return view;
    }

    private void adjustColliCount(int delta) {
        String currentStr = this.numColliEditText.getText().toString().trim();
        int current = Utils.isInteger(currentStr) ? Integer.parseInt(currentStr) : 1;
        int next = Math.max(0, current + delta);
        String nextStr = String.valueOf(next);
        this.numColliEditText.setText(nextStr);
        this.numColliEditText.setSelection(nextStr.length());
    }

    private void bindOrderSummary() {
        if (this.ordine == null || this.summaryBox == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        String ordNum = this.ordine.optString("IdOrdine", this.ordine.optString("ido", ""));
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
            this.summaryTitle.setText("Ordine " + ordNum + " Completo ✓");
        } else {
            boxBg.setColor(Color.parseColor("#FFFBEB"));
            boxBg.setStroke(Math.max(1, (int) density), Color.parseColor("#FCD34D"));
            pctBg.setColor(Color.parseColor("#D97706"));
            this.summaryTitle.setTextColor(Color.parseColor("#78350F"));
            this.summarySub.setTextColor(Color.parseColor("#92400E"));
            this.summaryTitle.setText("Ordine " + ordNum + " Parziale");
        }
        this.summaryBox.setBackground(boxBg);
        this.summaryPct.setBackground(pctBg);
        this.summaryPct.setText(pct + "%");
        this.summarySub.setText(completedRows + "/" + totalRows + " righe prelevate ("
                + Utils.formatQuantity(totalScan, totalQty) + " / " + Utils.formatQuantity(totalQty) + " pz)");
    }

    @Override
    public void onStart() {
        super.onStart();
        this.pickingActivity.setActionCompletaOrdineVisibility(false);
        this.pickingActivity.updateHeaderSubtitle("Chiusura ordine");
    }

    @Override
    public void onStop() {
        super.onStop();
        this.pickingActivity.setActionCompletaOrdineVisibility(true);
    }
}
