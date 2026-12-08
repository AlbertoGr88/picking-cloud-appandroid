package cloud.picking.app.pickingcloud.fragments;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.support.v7.widget.LinearLayoutManager;
import android.support.v7.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.activity.PickingActivity;
import cloud.picking.app.pickingcloud.adapter.ListaProdottiAdapter;
import cloud.picking.app.pickingcloud.helper.Utils;

public class ProdottiOrdineFragment extends Fragment {
    public static final String TAG = "ProdottiOrdine";
    private ListaProdottiAdapter adapter;
    private OnListFragmentInteractionListener mListener;
    private PickingActivity pickingActivity;
    private RecyclerView recyclerView;
    private View orderInfoBar;
    private TextView orderInfoLeft;
    private TextView orderInfoRight;
    private HorizontalScrollView orderChipsScroll;
    private LinearLayout orderChipsContainer;
    private String selectedOrderFilter = null;

    public interface OnListFragmentInteractionListener {
        void onListFragmentInteraction(JSONObject item, int position);
    }

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);
        if (context instanceof OnListFragmentInteractionListener) {
            this.mListener = (OnListFragmentInteractionListener) context;
            return;
        }
        throw new RuntimeException(context.toString() + " must implement OnListFragmentInteractionListener");
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        this.pickingActivity = (PickingActivity) getActivity();
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_prodotti_ordine, container, false);
        Context context = view.getContext();
        this.orderInfoBar = view.findViewById(R.id.order_info_bar);
        this.orderInfoLeft = (TextView) view.findViewById(R.id.order_info_left);
        this.orderInfoRight = (TextView) view.findViewById(R.id.order_info_right);
        if (this.orderInfoBar != null) {
            this.orderInfoBar.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (ProdottiOrdineFragment.this.pickingActivity != null) {
                        ProdottiOrdineFragment.this.pickingActivity.mostraDettagliOrdineDialog();
                    }
                }
            });
        }
        this.orderChipsScroll = (HorizontalScrollView) view.findViewById(R.id.order_chips_scroll);
        this.orderChipsContainer = (LinearLayout) view.findViewById(R.id.order_chips_container);
        this.recyclerView = (RecyclerView) view.findViewById(R.id.lista_prodotti_ordini);
        this.recyclerView.setLayoutManager(new LinearLayoutManager(context));
        bindDataAndHeaders();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (this.pickingActivity != null) {
            bindDataAndHeaders();
            this.pickingActivity.updateRowsHeader();
        }
    }

    private void bindDataAndHeaders() {
        if (this.pickingActivity == null || this.recyclerView == null) {
            return;
        }
        ArrayList<String> idOrdini = this.pickingActivity.getIdOrdini();
        boolean isMulti = idOrdini != null && idOrdini.size() > 1;
        boolean isGrouped = this.pickingActivity.isModalitaPrelievo();
        JSONArray prodotti = this.pickingActivity.getProdotti();

        this.adapter = new ListaProdottiAdapter(prodotti, this.mListener, isMulti && !isGrouped);
        if (this.selectedOrderFilter != null) {
            this.adapter.setOrderFilter(this.selectedOrderFilter);
        }
        this.recyclerView.setAdapter(this.adapter);

        // Calcola percorso ubicazioni (prima → ultima)
        String firstUbi = "";
        String lastUbi = "";
        if (prodotti != null) {
            for (int i = 0; i < prodotti.length(); i++) {
                JSONObject p = prodotti.optJSONObject(i);
                if (p != null) {
                    String u = p.optString("pub", "").trim();
                    if (!u.isEmpty()) {
                        if (firstUbi.isEmpty()) {
                            firstUbi = u;
                        }
                        lastUbi = u;
                    }
                }
            }
        }
        String routeText = "";
        if (!firstUbi.isEmpty()) {
            routeText = firstUbi.equalsIgnoreCase(lastUbi)
                    ? ("Ubicazione: " + firstUbi)
                    : ("Percorso: " + firstUbi + " → " + lastUbi);
        }

        ArrayList<JSONObject> ordiniObjects = this.pickingActivity.getOrdiniObjects();
        if (!isMulti) {
            if (this.orderChipsScroll != null) {
                this.orderChipsScroll.setVisibility(View.GONE);
            }
            JSONObject singleOrd = (ordiniObjects != null && !ordiniObjects.isEmpty()) ? ordiniObjects.get(0) : null;
            String dataCons = singleOrd != null ? singleOrd.optString("DataConsegna", singleOrd.optString("end", "")) : "";
            if (this.orderInfoLeft != null) {
                this.orderInfoLeft.setText(!dataCons.isEmpty() ? ("Data ordine: " + Utils.formatItalianDate(dataCons)) : "Ordine singolo");
            }
            if (this.orderInfoRight != null) {
                this.orderInfoRight.setText(routeText);
            }
        } else {
            if (this.orderInfoLeft != null) {
                this.orderInfoLeft.setText(isGrouped
                        ? "Modalità: Prodotti raggruppati per ubicazione"
                        : "Modalità: Suddivisa per ordine");
            }
            if (this.orderInfoRight != null) {
                this.orderInfoRight.setText(routeText);
            }
            if (!isGrouped && this.orderChipsScroll != null && this.orderChipsContainer != null) {
                buildOrderFilterChips(ordiniObjects, prodotti);
                this.orderChipsScroll.setVisibility(View.VISIBLE);
            } else if (this.orderChipsScroll != null) {
                this.orderChipsScroll.setVisibility(View.GONE);
            }
        }
    }

    private void buildOrderFilterChips(final ArrayList<JSONObject> ordiniObjects, final JSONArray prodotti) {
        if (this.orderChipsContainer == null || getContext() == null) {
            return;
        }
        this.orderChipsContainer.removeAllViews();
        int totalRows = prodotti != null ? prodotti.length() : 0;
        addChipView("Tutti (" + totalRows + ")", null, this.selectedOrderFilter == null, false);

        if (ordiniObjects == null) {
            return;
        }
        for (int i = 0; i < ordiniObjects.size(); i++) {
            JSONObject ord = ordiniObjects.get(i);
            if (ord == null) {
                continue;
            }
            String ido = ord.optString("ido", "");
            String num = ord.optString("IdOrdine", ido);
            String prio = Utils.getOrderPriorityDisplayLabel(ord);
            int ordTotal = 0;
            int ordDone = 0;
            if (prodotti != null) {
                for (int j = 0; j < prodotti.length(); j++) {
                    JSONObject p = prodotti.optJSONObject(j);
                    if (p != null && ido.equals(p.optString("ido", ""))) {
                        ordTotal++;
                        float q = Utils.floatRound(Float.parseFloat(p.optString("Qty", "0").replace(',', '.')), 3);
                        float s = Utils.floatRound(Float.parseFloat(p.optString("Scannerizzato", "0").replace(',', '.')), 3);
                        if (s >= q && q > 0.0f) {
                            ordDone++;
                        }
                    }
                }
            }
            boolean allCompleted = ordTotal > 0 && ordDone == ordTotal;
            StringBuilder label = new StringBuilder();
            if (allCompleted) {
                label.append("✓ ");
            }
            label.append("#").append(num);
            if (!prio.isEmpty()) {
                label.append(" ").append(prio);
            }
            label.append(" (").append(ordDone).append("/").append(ordTotal).append(")");
            boolean isSelected = ido.equals(this.selectedOrderFilter);
            addChipView(label.toString(), ido, isSelected, allCompleted);
        }
    }

    private void addChipView(String text, final String filterIdo, boolean isSelected, boolean isCompleted) {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        float density = ctx.getResources().getDisplayMetrics().density;
        TextView chip = new TextView(ctx);
        chip.setText(text);
        chip.setTextSize(11f);
        chip.setTypeface(null, Typeface.BOLD);
        int padH = (int) (density * 10);
        int padV = (int) (density * 4);
        chip.setPadding(padH, padV, padH, padV);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(density * 14);
        int strokePx = Math.max(1, (int) density);
        if (isSelected) {
            bg.setColor(Color.parseColor("#00647b"));
            chip.setTextColor(Color.WHITE);
        } else if (isCompleted) {
            bg.setColor(Color.parseColor("#D1FAE5"));
            bg.setStroke(strokePx, Color.parseColor("#6EE7B7"));
            chip.setTextColor(Color.parseColor("#065F46"));
        } else {
            bg.setColor(Color.WHITE);
            bg.setStroke(strokePx, Color.parseColor("#CBD5E1"));
            chip.setTextColor(Color.parseColor("#334155"));
        }
        chip.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = (int) (density * 6);
        chip.setLayoutParams(lp);

        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ProdottiOrdineFragment.this.selectedOrderFilter = filterIdo;
                if (ProdottiOrdineFragment.this.adapter != null) {
                    ProdottiOrdineFragment.this.adapter.setOrderFilter(filterIdo);
                }
                if (ProdottiOrdineFragment.this.pickingActivity != null) {
                    ProdottiOrdineFragment.this.buildOrderFilterChips(
                            ProdottiOrdineFragment.this.pickingActivity.getOrdiniObjects(),
                            ProdottiOrdineFragment.this.pickingActivity.getProdotti());
                }
            }
        });
        this.orderChipsContainer.addView(chip);
    }

    @Override
    public void onDetach() {
        super.onDetach();
        this.mListener = null;
    }
}
