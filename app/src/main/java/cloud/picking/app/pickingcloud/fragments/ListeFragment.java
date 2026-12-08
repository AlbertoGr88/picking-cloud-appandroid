package cloud.picking.app.pickingcloud.fragments;

import android.content.Context;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.support.v7.widget.LinearLayoutManager;
import android.support.v7.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.activity.ListeActivity;
import cloud.picking.app.pickingcloud.adapter.ListeAdapter;

public class ListeFragment extends Fragment {
    public static final String TAG = "Liste";
    private ListeAdapter adapter;
    private TextView emptyView;
    private ListeActivity listeActivity;
    private OnListFragmentInteractionListener mListener;
    private RecyclerView recyclerView;

    public interface OnListFragmentInteractionListener {
        void onListFragmentInteraction(JSONObject item);
        void onListFragmentLongClick(JSONObject item);
    }

    private void updateHeaderAndEmpty(JSONArray liste) {
        int total = liste != null ? liste.length() : 0;
        int completed = 0;
        if (liste != null) {
            for (int i = 0; i < total; i++) {
                JSONObject item = liste.optJSONObject(i);
                if (item != null && "1".equals(item.optString("completata", item.optString("completa", "0")))) {
                    completed++;
                }
            }
        }
        int inProgress = total - completed;
        if (this.emptyView != null) {
            this.emptyView.setVisibility(total == 0 ? View.VISIBLE : View.GONE);
        }
        if (this.listeActivity != null && this.listeActivity.getSupportActionBar() != null) {
            this.listeActivity.getSupportActionBar().setTitle(R.string.liste_prodotti);
            if (total > 0) {
                String totalLbl = total == 1 ? "1 lista" : (total + " liste");
                this.listeActivity.getSupportActionBar().setSubtitle(
                        totalLbl + " (" + inProgress + " in corso · " + completed + " complete)");
            } else {
                this.listeActivity.getSupportActionBar().setSubtitle(null);
            }
        }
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
        this.listeActivity = (ListeActivity) getActivity();
        this.listeActivity.setFragmentRefreshListener(new ListeActivity.FragmentRefreshListener() {
            @Override
            public void onRefresh(JSONArray liste) {
                if (ListeFragment.this.adapter != null) {
                    ListeFragment.this.adapter.setData(liste);
                }
                ListeFragment.this.updateHeaderAndEmpty(liste);
            }
        });
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        this.listeActivity.getAddLista().show();
        View view = inflater.inflate(R.layout.fragment_liste, container, false);
        Context context = view.getContext();
        this.emptyView = (TextView) view.findViewById(R.id.lista_empty_view);
        this.recyclerView = (RecyclerView) view.findViewById(R.id.lista_prodotti_ordini);
        this.recyclerView.setLayoutManager(new LinearLayoutManager(context));
        JSONArray liste = this.listeActivity.getListe();
        this.adapter = new ListeAdapter(liste, this.mListener);
        this.recyclerView.setAdapter(this.adapter);
        updateHeaderAndEmpty(liste);
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (this.listeActivity != null) {
            JSONArray liste = this.listeActivity.getListe();
            if (this.adapter != null) {
                this.adapter.setData(liste);
            }
            updateHeaderAndEmpty(liste);
        }
    }

    @Override
    public void onDetach() {
        super.onDetach();
        this.mListener = null;
    }
}
