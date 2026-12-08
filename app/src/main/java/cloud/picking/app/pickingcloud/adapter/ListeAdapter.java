package cloud.picking.app.pickingcloud.adapter;

import android.content.Context;
import android.graphics.Color;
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
import cloud.picking.app.pickingcloud.fragments.ListeFragment;
import cloud.picking.app.pickingcloud.helper.Utils;

public class ListeAdapter extends RecyclerView.Adapter<ListeAdapter.ViewHolder> {
    private Context c;
    private final ListeFragment.OnListFragmentInteractionListener mListener;
    private JSONArray mValues;

    public class ViewHolder extends RecyclerView.ViewHolder {
        public final View mCardRoot;
        public final View mAccentBar;
        public final TextView mNomeView;
        public final TextView mStatusBadge;
        public final TextView mDateView;
        public final TextView mCountView;
        public JSONObject mItem;
        public final View mView;

        public ViewHolder(View view) {
            super(view);
            this.mView = view;
            this.mCardRoot = view.findViewById(R.id.lista_card_root);
            this.mAccentBar = view.findViewById(R.id.lista_accent_bar);
            this.mNomeView = (TextView) view.findViewById(R.id.nome);
            this.mStatusBadge = (TextView) view.findViewById(R.id.lista_status_badge);
            this.mDateView = (TextView) view.findViewById(R.id.lista_date_text);
            this.mCountView = (TextView) view.findViewById(R.id.lista_count_text);
        }
    }

    public ListeAdapter(JSONArray items, ListeFragment.OnListFragmentInteractionListener listener) {
        this.mValues = items != null ? items : new JSONArray();
        this.mListener = listener;
    }

    @Override
    public int getItemCount() {
        return this.mValues != null ? this.mValues.length() : 0;
    }

    @Override
    public void onBindViewHolder(final ViewHolder holder, int position) {
        try {
            holder.mItem = this.mValues.getJSONObject(position);
            String nome = holder.mItem.optString("nome", "");
            JSONArray prodottiArr = holder.mItem.optJSONArray("prodotti");
            int numProdotti = prodottiArr != null ? prodottiArr.length() : 0;
            float totalPieces = 0.0f;
            if (prodottiArr != null) {
                for (int i = 0; i < prodottiArr.length(); i++) {
                    JSONObject prod = prodottiArr.optJSONObject(i);
                    if (prod != null) {
                        String rawQ = prod.optString("quantita", "0").replace(',', '.');
                        if (Utils.isFloat(rawQ)) {
                            totalPieces = Utils.floatRound(totalPieces + Float.parseFloat(rawQ), 3);
                        }
                    }
                }
            }
            String dataRaw = holder.mItem.optString("data_creazione", holder.mItem.optString("data", ""));
            String data = Utils.getDateFromStr(dataRaw);
            boolean completata = holder.mItem.optString("completata", holder.mItem.optString("completa", "0")).equals("1");

            float density = this.c.getResources().getDisplayMetrics().density;
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(Color.WHITE);
            cardBg.setCornerRadius(density * 10f);
            cardBg.setStroke(Math.max(1, (int) density), Color.parseColor("#E2E8F0"));
            holder.mCardRoot.setBackground(cardBg);

            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(density * 10f);
            if (completata) {
                holder.mAccentBar.setBackgroundColor(Color.parseColor("#059669"));
                badgeBg.setColor(Color.parseColor("#D1FAE5"));
                holder.mStatusBadge.setText("COMPLETATA ✓");
                holder.mStatusBadge.setTextColor(Color.parseColor("#065F46"));
            } else {
                holder.mAccentBar.setBackgroundColor(Color.parseColor("#F59E0B"));
                badgeBg.setColor(Color.parseColor("#FEF3C7"));
                holder.mStatusBadge.setText("IN CORSO");
                holder.mStatusBadge.setTextColor(Color.parseColor("#92400E"));
            }
            holder.mStatusBadge.setBackground(badgeBg);

            holder.mNomeView.setText(nome);
            holder.mDateView.setText(data);
            String artLbl = numProdotti == 1 ? "1 articolo" : (numProdotti + " articoli");
            holder.mCountView.setText(artLbl + " · " + Utils.formatQuantity(totalPieces) + " pz");

            holder.mCardRoot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (ListeAdapter.this.mListener != null) {
                        ListeAdapter.this.mListener.onListFragmentInteraction(holder.mItem);
                    }
                }
            });
            holder.mCardRoot.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    if (ListeAdapter.this.mListener != null) {
                        ListeAdapter.this.mListener.onListFragmentLongClick(holder.mItem);
                    }
                    return true;
                }
            });
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        this.c = parent.getContext();
        return new ViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.fragment_liste_item, parent, false));
    }

    public void setData(JSONArray items) {
        this.mValues = items != null ? items : new JSONArray();
        notifyDataSetChanged();
    }
}
