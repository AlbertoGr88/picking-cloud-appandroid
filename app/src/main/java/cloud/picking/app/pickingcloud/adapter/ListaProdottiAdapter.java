package cloud.picking.app.pickingcloud.adapter;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.support.v7.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.fragments.ProdottiOrdineFragment;
import cloud.picking.app.pickingcloud.helper.Utils;

public class ListaProdottiAdapter extends RecyclerView.Adapter<ListaProdottiAdapter.ViewHolder> {
    private Context c;
    private final ProdottiOrdineFragment.OnListFragmentInteractionListener mListener;
    private JSONArray mAllValues;
    private List<JSONObject> mFilteredValues = new ArrayList<>();
    private List<Integer> mOriginalIndices = new ArrayList<>();
    private final boolean showOrderNumber;
    private String filterOrderIdo = null;

    public class ViewHolder extends RecyclerView.ViewHolder {
        public final LinearLayout mBreakdownContainer;
        public final TextView mDescrizione;
        public final TextView mEvaso;
        public final TextView mIdView;
        public JSONObject mItem;
        public final TextView mNoteRiga;
        public final TextView mOrdineBadge;
        public final ProgressBar mProgresso;
        public final TextView mQuantita;
        public final LinearLayout mStatusBox;
        public final TextView mStatusLabel;
        public final TextView mStatusVal;
        public final TextView mUbicazione;
        public final View mView;

        public ViewHolder(View view) {
            super(view);
            this.mView = view;
            this.mIdView = (TextView) view.findViewById(R.id.prodotto_id);
            this.mUbicazione = (TextView) view.findViewById(R.id.prodotto_ubicazione);
            this.mOrdineBadge = (TextView) view.findViewById(R.id.prodotto_ordine_badge);
            this.mDescrizione = (TextView) view.findViewById(R.id.prodotto_descrizione);
            this.mNoteRiga = (TextView) view.findViewById(R.id.prodotto_note_riga);
            this.mBreakdownContainer = (LinearLayout) view.findViewById(R.id.prodotto_breakdown_container);
            this.mStatusBox = (LinearLayout) view.findViewById(R.id.prodotto_status_box);
            this.mStatusLabel = (TextView) view.findViewById(R.id.prodotto_status_label);
            this.mStatusVal = (TextView) view.findViewById(R.id.prodotto_status_val);
            this.mQuantita = (TextView) view.findViewById(R.id.prodotto_quantita);
            this.mEvaso = (TextView) view.findViewById(R.id.prodotto_evaso);
            this.mProgresso = (ProgressBar) view.findViewById(R.id.prodotto_progresso);
        }
    }

    public ListaProdottiAdapter(JSONArray items, ProdottiOrdineFragment.OnListFragmentInteractionListener listener) {
        this(items, listener, false);
    }

    public ListaProdottiAdapter(JSONArray items, ProdottiOrdineFragment.OnListFragmentInteractionListener listener, boolean showOrderNumber) {
        this.mAllValues = items != null ? items : new JSONArray();
        this.mListener = listener;
        this.showOrderNumber = showOrderNumber;
        rebuildFilteredList();
    }

    public void setOrderFilter(String orderIdo) {
        this.filterOrderIdo = (orderIdo == null || orderIdo.trim().isEmpty()) ? null : orderIdo.trim();
        rebuildFilteredList();
        notifyDataSetChanged();
    }

    public String getOrderFilter() {
        return this.filterOrderIdo;
    }

    private void rebuildFilteredList() {
        this.mFilteredValues.clear();
        this.mOriginalIndices.clear();
        if (this.mAllValues == null) {
            return;
        }
        for (int i = 0; i < this.mAllValues.length(); i++) {
            JSONObject item = this.mAllValues.optJSONObject(i);
            if (item == null) {
                continue;
            }
            if (this.filterOrderIdo == null
                    || this.filterOrderIdo.equals(item.optString("ido", ""))
                    || this.filterOrderIdo.equals(item.optString("IdOrdine", ""))) {
                this.mFilteredValues.add(item);
                this.mOriginalIndices.add(i);
            }
        }
    }

    @Override
    public int getItemCount() {
        return this.mFilteredValues.size();
    }

    @Override
    public void onBindViewHolder(final ViewHolder holder, final int position) {
        JSONObject item = this.mFilteredValues.get(position);
        final int originalPosition = this.mOriginalIndices.get(position);
        float density = holder.mView.getResources().getDisplayMetrics().density;

        String idProdotto = item.has("pid") ? item.optString("pid", "") : item.optString("IdProdotto", "");
        String descrizione = item.optString("pde", "");
        String pub = item.optString("pub", "").trim();
        String noteStr = item.optString("notes", item.optString("Notes", "")).trim();
        Float qty = Utils.floatRound(Float.valueOf(item.optString("Qty", "0").replace(',', '.')), 3);
        Float scannerizzato = Utils.floatRound(Float.valueOf(item.optString("Scannerizzato", "0").replace(',', '.')), 3);

        holder.mItem = item;
        holder.mIdView.setText("COD. " + idProdotto);
        holder.mDescrizione.setText(descrizione);
        holder.mQuantita.setText(Utils.formatQuantity(qty));
        holder.mEvaso.setText(Utils.formatQuantity(scannerizzato, qty));

        // Badge Ubicazione
        if (holder.mUbicazione != null) {
            if (!pub.isEmpty()) {
                GradientDrawable ubiBg = new GradientDrawable();
                ubiBg.setColor(Color.parseColor("#00647b"));
                ubiBg.setCornerRadius(density * 4);
                holder.mUbicazione.setBackground(ubiBg);
                holder.mUbicazione.setText("UBI " + pub);
                holder.mUbicazione.setVisibility(View.VISIBLE);
            } else {
                holder.mUbicazione.setVisibility(View.GONE);
            }
        }

        // Badge Ordine (in modalità Suddivisa su più ordini)
        if (holder.mOrdineBadge != null) {
            if (this.showOrderNumber) {
                String ordNum = item.optString("IdOrdine", item.optString("ido", "")).trim();
                String prioLbl = item.optString("PrioritaLabel", "").trim();
                String rawCol = item.optString("PrioritaColore", "").trim();
                if (!ordNum.isEmpty()) {
                    String badgeText = !prioLbl.isEmpty() ? ("Ord. " + ordNum + " • " + prioLbl) : ("Ord. " + ordNum);
                    GradientDrawable ordBg = new GradientDrawable();
                    ordBg.setCornerRadius(density * 4);
                    if (!rawCol.isEmpty()) {
                        int bgCol = Color.parseColor("#64748B");
                        try {
                            bgCol = Color.parseColor(rawCol);
                        } catch (IllegalArgumentException ignored) {
                        }
                        ordBg.setColor(bgCol);
                        double lum = (0.299 * Color.red(bgCol) + 0.587 * Color.green(bgCol) + 0.114 * Color.blue(bgCol)) / 255.0;
                        holder.mOrdineBadge.setTextColor(lum > 0.68 ? Color.parseColor("#1E293B") : Color.WHITE);
                    } else {
                        ordBg.setColor(Color.parseColor("#E2E8F0"));
                        ordBg.setStroke(Math.max(1, (int) density), Color.parseColor("#CBD5E1"));
                        holder.mOrdineBadge.setTextColor(Color.parseColor("#1E293B"));
                    }
                    holder.mOrdineBadge.setBackground(ordBg);
                    holder.mOrdineBadge.setText(badgeText);
                    holder.mOrdineBadge.setVisibility(View.VISIBLE);
                } else {
                    holder.mOrdineBadge.setVisibility(View.GONE);
                }
            } else {
                holder.mOrdineBadge.setVisibility(View.GONE);
            }
        }

        // Note riga
        if (holder.mNoteRiga != null) {
            if (!noteStr.isEmpty()) {
                holder.mNoteRiga.setText("Nota: " + noteStr);
                holder.mNoteRiga.setVisibility(View.VISIBLE);
            } else {
                holder.mNoteRiga.setVisibility(View.GONE);
            }
        }

        // Mini-badge di smistamento per prodotto raggruppato su più ordini
        if (holder.mBreakdownContainer != null) {
            JSONArray breakdown = item.optJSONArray("ordini_breakdown");
            if (!this.showOrderNumber && breakdown != null && breakdown.length() > 1) {
                holder.mBreakdownContainer.removeAllViews();
                holder.mBreakdownContainer.setVisibility(View.VISIBLE);
                for (int i = 0; i < breakdown.length(); i++) {
                    JSONObject entry = breakdown.optJSONObject(i);
                    if (entry == null) {
                        continue;
                    }
                    String eNum = entry.optString("IdOrdine", entry.optString("ido", ""));
                    String ePrio = entry.optString("PrioritaLabel", "");
                    float eQty = Utils.floatRound(Float.parseFloat(entry.optString("Qty", "0").replace(',', '.')), 3);
                    float eScan = Utils.floatRound(Float.parseFloat(entry.optString("Scannerizzato", "0").replace(',', '.')), 3);
                    boolean eDone = eScan >= eQty && eQty > 0.0f;

                    TextView chip = new TextView(holder.mView.getContext());
                    chip.setTextSize(10.5f);
                    chip.setTypeface(null, Typeface.BOLD);
                    int padH = (int) (density * 6);
                    int padV = (int) (density * 2);
                    chip.setPadding(padH, padV, padH, padV);

                    GradientDrawable chipBg = new GradientDrawable();
                    chipBg.setCornerRadius(density * 4);
                    if (eDone) {
                        chipBg.setColor(Color.parseColor("#D1FAE5"));
                        chip.setTextColor(Color.parseColor("#065F46"));
                    } else if (eScan > 0.0f) {
                        chipBg.setColor(Color.parseColor("#FEF3C7"));
                        chip.setTextColor(Color.parseColor("#92400E"));
                    } else {
                        chipBg.setColor(Color.parseColor("#F1F5F9"));
                        chip.setTextColor(Color.parseColor("#334155"));
                    }
                    chip.setBackground(chipBg);

                    StringBuilder sbChip = new StringBuilder();
                    if (eDone) {
                        sbChip.append("✓ ");
                    }
                    sbChip.append("Ord. ").append(eNum);
                    if (!ePrio.isEmpty()) {
                        sbChip.append(" [").append(ePrio).append("]");
                    }
                    sbChip.append(": ")
                            .append(Utils.formatQuantity(eScan, eQty))
                            .append(" / ")
                            .append(Utils.formatQuantity(eQty));
                    chip.setText(sbChip.toString());

                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    if (i > 0) {
                        lp.topMargin = (int) (density * 3);
                    }
                    chip.setLayoutParams(lp);
                    holder.mBreakdownContainer.addView(chip);
                }
            } else {
                holder.mBreakdownContainer.setVisibility(View.GONE);
            }
        }

        // Box Stato riga (Completata / Evasa parziale / Da evadere)
        boolean isComplete = scannerizzato >= qty && qty > 0.0f;
        boolean isPartial = scannerizzato > 0.0f && scannerizzato < qty;
        if (holder.mStatusBox != null && holder.mStatusLabel != null && holder.mStatusVal != null) {
            GradientDrawable statusBg = new GradientDrawable();
            statusBg.setCornerRadius(density * 6);
            int strokePx = Math.max(1, (int) density);
            if (isComplete) {
                statusBg.setColor(Color.parseColor("#D1FAE5"));
                statusBg.setStroke(strokePx, Color.parseColor("#6EE7B7"));
                holder.mStatusLabel.setTextColor(Color.parseColor("#065F46"));
                holder.mStatusVal.setTextColor(Color.parseColor("#064E3B"));
                holder.mStatusLabel.setText("COMPLETA ✓");
                holder.mView.setBackgroundColor(Color.parseColor("#F0FDF4"));
            } else if (isPartial) {
                statusBg.setColor(Color.parseColor("#FEF3C7"));
                statusBg.setStroke(strokePx, Color.parseColor("#FCD34D"));
                holder.mStatusLabel.setTextColor(Color.parseColor("#92400E"));
                holder.mStatusVal.setTextColor(Color.parseColor("#78350F"));
                holder.mStatusLabel.setText("EVASA");
                holder.mView.setBackgroundColor(Color.WHITE);
            } else {
                statusBg.setColor(Color.parseColor("#F1F5F9"));
                statusBg.setStroke(strokePx, Color.parseColor("#E2E8F0"));
                holder.mStatusLabel.setTextColor(Color.parseColor("#64748B"));
                holder.mStatusVal.setTextColor(Color.parseColor("#1E293B"));
                holder.mStatusLabel.setText("DA EVADERE");
                holder.mView.setBackgroundColor(Color.WHITE);
            }
            holder.mStatusBox.setBackground(statusBg);
            holder.mStatusVal.setText(Utils.formatQuantity(scannerizzato, qty) + " / " + Utils.formatQuantity(qty));
        }

        Utils.updateOrderProgressBar(holder.mProgresso, scannerizzato, qty);

        holder.mView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (ListaProdottiAdapter.this.mListener != null) {
                    ListaProdottiAdapter.this.mListener.onListFragmentInteraction(holder.mItem, originalPosition);
                }
            }
        });
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        this.c = parent.getContext();
        return new ViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.fragment_prodotti_ordine_list_item, parent, false));
    }
}
