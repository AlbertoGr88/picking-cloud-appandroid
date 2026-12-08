package cloud.picking.app.pickingcloud.adapter;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.support.v7.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.helper.Utils;

public class ProdottiListaAdapter extends RecyclerView.Adapter<ProdottiListaAdapter.ViewHolder> {
    private Context c;
    private ListListener mListener;
    private JSONArray mValues;

    public interface ListListener {
        void onSingleClick(JSONObject item, int position);
        void onLongClick(JSONObject item, int position);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {
        public final View mCard;
        public final TextView mBadge;
        public final TextView mDescrizione;
        public final TextView mIdView;
        public final View mQtyBox;
        public JSONObject mItem;
        public final TextView mQuantita;
        public final View mView;

        public ViewHolder(View view) {
            super(view);
            this.mView = view;
            this.mCard = view.findViewById(R.id.prodotto_lista_card);
            this.mIdView = (TextView) view.findViewById(R.id.prodotto_id);
            this.mBadge = (TextView) view.findViewById(R.id.prodotto_lista_badge);
            this.mDescrizione = (TextView) view.findViewById(R.id.prodotto_descrizione);
            this.mQtyBox = view.findViewById(R.id.prodotto_lista_qty_box);
            this.mQuantita = (TextView) view.findViewById(R.id.prodotto_quantita);
        }
    }

    public ProdottiListaAdapter(JSONArray items, ListListener listener) {
        this.mValues = items != null ? items : new JSONArray();
        this.mListener = listener;
    }

    @Override
    public int getItemCount() {
        return this.mValues != null ? this.mValues.length() : 0;
    }

    public JSONObject getItemAt(int position) {
        if (this.mValues == null || position < 0 || position >= this.mValues.length()) {
            return null;
        }
        return this.mValues.optJSONObject(position);
    }

    @Override
    public void onBindViewHolder(final ViewHolder holder, final int position) {
        try {
            JSONObject item = this.mValues.getJSONObject(position);
            String id = item.optString("id", item.optString("barcode", ""));
            String descrizione = item.optString("descrizione", "").trim();
            String quantitaRaw = item.optString("quantita", "0").replace(',', '.');
            String quantita = Utils.isFloat(quantitaRaw)
                    ? Utils.formatQuantity(Float.parseFloat(quantitaRaw))
                    : quantitaRaw;
            boolean isUnknown = descrizione.isEmpty();

            float density = this.c.getResources().getDisplayMetrics().density;
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(Color.WHITE);
            cardBg.setCornerRadius(density * 10f);
            cardBg.setStroke(Math.max(1, (int) density),
                    isUnknown ? Color.parseColor("#FDE68A") : Color.parseColor("#E2E8F0"));
            holder.mCard.setBackground(cardBg);

            GradientDrawable qtyBg = new GradientDrawable();
            qtyBg.setCornerRadius(density * 8f);
            if (isUnknown) {
                qtyBg.setColor(Color.parseColor("#FFFBEB"));
                qtyBg.setStroke(Math.max(1, (int) density), Color.parseColor("#FDE68A"));
                holder.mIdView.setTextColor(Color.parseColor("#92400E"));
                holder.mQuantita.setTextColor(Color.parseColor("#92400E"));

                GradientDrawable badgeBg = new GradientDrawable();
                badgeBg.setCornerRadius(density * 6f);
                badgeBg.setColor(Color.parseColor("#FEF3C7"));
                holder.mBadge.setBackground(badgeBg);
                holder.mBadge.setVisibility(View.VISIBLE);

                holder.mDescrizione.setText("Prodotto non trovato in archivio");
                holder.mDescrizione.setTextColor(Color.parseColor("#64748B"));
                holder.mDescrizione.setTypeface(null, Typeface.ITALIC);
            } else {
                qtyBg.setColor(Color.parseColor("#ECFEFF"));
                qtyBg.setStroke(Math.max(1, (int) density), Color.parseColor("#A5F3FC"));
                holder.mIdView.setTextColor(Color.parseColor("#00647b"));
                holder.mQuantita.setTextColor(Color.parseColor("#00647b"));
                holder.mBadge.setVisibility(View.GONE);

                holder.mDescrizione.setText(descrizione);
                holder.mDescrizione.setTextColor(Color.parseColor("#1E293B"));
                holder.mDescrizione.setTypeface(null, Typeface.NORMAL);
            }
            holder.mQtyBox.setBackground(qtyBg);

            holder.mItem = item;
            holder.mIdView.setText(id);
            holder.mQuantita.setText(quantita);

            holder.mCard.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int pos = holder.getAdapterPosition();
                    if (ProdottiListaAdapter.this.mListener != null && pos != RecyclerView.NO_POSITION) {
                        ProdottiListaAdapter.this.mListener.onSingleClick(holder.mItem, pos);
                    }
                }
            });
            holder.mCard.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    int pos = holder.getAdapterPosition();
                    if (ProdottiListaAdapter.this.mListener != null && pos != RecyclerView.NO_POSITION) {
                        ProdottiListaAdapter.this.mListener.onLongClick(holder.mItem, pos);
                        return true;
                    }
                    return false;
                }
            });
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        this.c = parent.getContext();
        return new ViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.fragment_prodotti_lista_list_item, parent, false));
    }

    public void setData(JSONArray items) {
        this.mValues = items != null ? items : new JSONArray();
        notifyDataSetChanged();
    }

    public void setListener(ListListener listener) {
        this.mListener = listener;
    }
}
