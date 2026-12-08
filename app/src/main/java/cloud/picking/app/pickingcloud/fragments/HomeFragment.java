package cloud.picking.app.pickingcloud.fragments;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.support.v4.app.Fragment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import cloud.picking.app.pickingcloud.BuildConfig;
import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.activity.ListeActivity;
import cloud.picking.app.pickingcloud.activity.MainActivity;
import cloud.picking.app.pickingcloud.activity.OrdiniActivity;
import cloud.picking.app.pickingcloud.activity.ProdottiActivity;
import cloud.picking.app.pickingcloud.activity.SyncActivity;
import cloud.picking.app.pickingcloud.activity.UbicazioneActivity;
import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.UpdatesTracker;
import cloud.picking.app.pickingcloud.helper.Utils;
import cloud.picking.app.pickingcloud.model.Lista;
import cloud.picking.app.pickingcloud.model.Ordine;
import cloud.picking.app.pickingcloud.model.UbicazioneTemporanea;

public class HomeFragment extends Fragment {
    private Context c;
    private MainActivity mainActivity;
    private SharedPref sharedPref;

    private LinearLayout syncBanner;
    private TextView syncTitle;
    private TextView syncSubtitle;
    private TextView btnSync;

    private LinearLayout boxOrdiniCoda;
    private TextView valoreOrdiniCoda;
    private ProgressBar progressOrdiniCoda;
    private TextView prioritaOrdiniCoda;
    private TextView dailyProgressLabel;
    private ProgressBar dailyProgressBar;

    private LinearLayout gridRow1;
    private LinearLayout gridRow2;
    private LinearLayout boxOrdiniCompletati;
    private TextView valoreOrdiniCompletati;
    private TextView subOrdiniCompletati;
    private ProgressBar progressOrdiniCompletati;

    private LinearLayout boxUbicazioni;
    private TextView valoreUbicazioni;
    private ProgressBar progressUbicazioni;

    private LinearLayout boxListe;
    private TextView valoreListe;
    private ProgressBar progressListe;

    private LinearLayout boxProdotti;

    private LinearLayout kpiFooter;
    private TextView operatorNameView;
    private TextView operatorStatsView;
    private TextView appVersionView;

    private JSONArray ordiniCompletati;
    private JSONArray ordiniInCoda;

    private class Carica extends AsyncTask<Void, Void, Integer> {
        private int countListe;
        private int countOrdiniCoda;
        private int countOrdiniCodaPrioritari;
        private int countOrdiniCompletati;
        private int countOrdiniDaSync;
        private int countUbicazioni;
        private int dailyOrders;
        private int dailyRows;
        private float dailyPieces;

        private Carica() {
        }

        @Override
        protected void onPreExecute() {
            super.onPreExecute();
            HomeFragment.this.progressOrdiniCoda.setVisibility(View.VISIBLE);
            HomeFragment.this.valoreOrdiniCoda.setVisibility(View.GONE);
            HomeFragment.this.prioritaOrdiniCoda.setVisibility(View.GONE);

            HomeFragment.this.progressOrdiniCompletati.setVisibility(View.VISIBLE);
            HomeFragment.this.valoreOrdiniCompletati.setVisibility(View.GONE);

            HomeFragment.this.progressUbicazioni.setVisibility(View.VISIBLE);
            HomeFragment.this.valoreUbicazioni.setVisibility(View.GONE);

            HomeFragment.this.progressListe.setVisibility(View.VISIBLE);
            HomeFragment.this.valoreListe.setVisibility(View.GONE);
        }

        @Override
        protected Integer doInBackground(Void... voids) {
            Ordine ordine = new Ordine(HomeFragment.this.sharedPref);
            ordine.load();
            HomeFragment.this.ordiniInCoda = ordine.getCoda();
            HomeFragment.this.ordiniCompletati = ordine.getCompletati();
            this.countOrdiniCoda = HomeFragment.this.ordiniInCoda.length();
            this.countOrdiniCodaPrioritari = 0;
            for (int i = 0; i < this.countOrdiniCoda; i++) {
                JSONObject item = HomeFragment.this.ordiniInCoda.optJSONObject(i);
                if (Utils.hasOrderPriority(item)) {
                    this.countOrdiniCodaPrioritari++;
                }
            }
            this.countOrdiniCompletati = HomeFragment.this.ordiniCompletati.length();
            this.countOrdiniDaSync = ordine.getDaSincronizzare().length();

            UbicazioneTemporanea ubicazioneTemporanea = new UbicazioneTemporanea(HomeFragment.this.sharedPref);
            ubicazioneTemporanea.load();
            this.countUbicazioni = ubicazioneTemporanea.get().length();

            Lista lista = new Lista(HomeFragment.this.sharedPref);
            lista.load();
            this.countListe = lista.getCompletedCount();

            this.dailyOrders = HomeFragment.this.sharedPref.getDailyOrdersCompletedCount();
            this.dailyRows = HomeFragment.this.sharedPref.getDailyRowsPickedCount();
            this.dailyPieces = HomeFragment.this.sharedPref.getDailyPiecesPickedCount();

            UpdatesTracker.setOrdiniInCoda(this.countOrdiniCoda);
            return null;
        }

        @Override
        protected void onPostExecute(Integer result) {
            super.onPostExecute(result);
            if (!HomeFragment.this.isAdded() || HomeFragment.this.c == null) {
                return;
            }

            // 1. Ordini in coda + priorità + avanzamento giornaliero
            HomeFragment.this.progressOrdiniCoda.setVisibility(View.GONE);
            HomeFragment.this.valoreOrdiniCoda.setText(String.valueOf(this.countOrdiniCoda));
            HomeFragment.this.valoreOrdiniCoda.setVisibility(View.VISIBLE);
            if (this.countOrdiniCodaPrioritari > 0) {
                HomeFragment.this.prioritaOrdiniCoda.setText(
                        "★ " + HomeFragment.this.getString(R.string.ordini_con_priorita_count, this.countOrdiniCodaPrioritari));
                HomeFragment.this.prioritaOrdiniCoda.setVisibility(View.VISIBLE);
            } else {
                HomeFragment.this.prioritaOrdiniCoda.setVisibility(View.GONE);
            }

            int totalDayOrders = this.dailyOrders + this.countOrdiniCoda;
            int dayPct = totalDayOrders > 0 ? Math.min(100, (int) Math.round((this.dailyOrders * 100.0d) / totalDayOrders)) : 0;
            String evasiLbl = this.dailyOrders == 1 ? "1 evaso oggi" : (this.dailyOrders + " evasi oggi");
            if (totalDayOrders > 0) {
                HomeFragment.this.dailyProgressLabel.setText(evasiLbl + " (" + dayPct + "%)");
            } else {
                HomeFragment.this.dailyProgressLabel.setText(evasiLbl);
            }
            HomeFragment.this.dailyProgressBar.setProgress(dayPct);

            // 2. Completati / Ubicazioni / Liste
            HomeFragment.this.progressOrdiniCompletati.setVisibility(View.GONE);
            HomeFragment.this.valoreOrdiniCompletati.setText(String.valueOf(this.countOrdiniCompletati));
            HomeFragment.this.valoreOrdiniCompletati.setVisibility(View.VISIBLE);
            if (this.countOrdiniCompletati > 0) {
                HomeFragment.this.subOrdiniCompletati.setText("da inviare");
                HomeFragment.this.subOrdiniCompletati.setTextColor(Color.parseColor("#B45309"));
            } else {
                HomeFragment.this.subOrdiniCompletati.setText("allineato");
                HomeFragment.this.subOrdiniCompletati.setTextColor(Color.parseColor("#047857"));
            }

            HomeFragment.this.progressUbicazioni.setVisibility(View.GONE);
            HomeFragment.this.valoreUbicazioni.setText(String.valueOf(this.countUbicazioni));
            HomeFragment.this.valoreUbicazioni.setVisibility(View.VISIBLE);

            HomeFragment.this.progressListe.setVisibility(View.GONE);
            HomeFragment.this.valoreListe.setText(String.valueOf(this.countListe));
            HomeFragment.this.valoreListe.setVisibility(View.VISIBLE);

            // 3. Banner sincronizzazione & stato rete
            HomeFragment.this.updateSyncBanner(this.countOrdiniDaSync, this.countUbicazioni, this.countListe);

            // 4. KPI operatore
            String righeLbl = this.dailyRows == 1 ? "1 riga" : (this.dailyRows + " righe");
            HomeFragment.this.operatorStatsView.setText(
                    "Oggi: " + righeLbl + " · " + Utils.formatQuantity(this.dailyPieces) + " pz prelevati");

            if (HomeFragment.this.mainActivity != null) {
                HomeFragment.this.mainActivity.updateConnectionPill();
            }
        }
    }

    private void applyCardBackground(View view, int bgColor, int strokeColor, float radiusDp) {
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

    private void updateSyncBanner(int pendingOrdini, int pendingUbicazioni, int pendingListe) {
        boolean isOnline = Utils.isConnected(this.c);
        int totalPending = pendingOrdini + pendingUbicazioni + pendingListe;
        String lastSync = this.sharedPref.lastSync();
        if (lastSync == null || lastSync.trim().isEmpty()) {
            lastSync = "-";
        }

        StringBuilder details = new StringBuilder();
        if (pendingOrdini > 0) {
            details.append(pendingOrdini).append(pendingOrdini == 1 ? " ordine" : " ordini");
        }
        if (pendingUbicazioni > 0) {
            if (details.length() > 0) {
                details.append(", ");
            }
            details.append(pendingUbicazioni).append(pendingUbicazioni == 1 ? " ubicazione" : " ubicazioni");
        }
        if (pendingListe > 0) {
            if (details.length() > 0) {
                details.append(", ");
            }
            details.append(pendingListe).append(pendingListe == 1 ? " lista" : " liste");
        }

        if (!isOnline) {
            applyCardBackground(this.syncBanner, Color.parseColor("#FEF2F2"), Color.parseColor("#FCA5A5"), 10f);
            this.syncTitle.setTextColor(Color.parseColor("#991B1B"));
            this.syncSubtitle.setTextColor(Color.parseColor("#B91C1C"));
            this.syncTitle.setText("Modalità Offline attiva");
            if (totalPending > 0) {
                this.syncSubtitle.setText(totalPending + " modifiche in locale (" + details.toString() + ")");
            } else {
                this.syncSubtitle.setText("Puoi continuare il picking · Ultima sync: " + lastSync);
            }
            this.btnSync.setVisibility(View.GONE);
        } else if (totalPending > 0) {
            applyCardBackground(this.syncBanner, Color.parseColor("#FFFBEB"), Color.parseColor("#FCD34D"), 10f);
            this.syncTitle.setTextColor(Color.parseColor("#92400E"));
            this.syncSubtitle.setTextColor(Color.parseColor("#B45309"));
            this.syncTitle.setText(totalPending + (totalPending == 1 ? " modifica da sincronizzare" : " modifiche da sincronizzare"));
            this.syncSubtitle.setText("Ultima sync: " + lastSync + " · " + details.toString());
            this.btnSync.setVisibility(View.VISIBLE);
        } else {
            applyCardBackground(this.syncBanner, Color.parseColor("#ECFDF5"), Color.parseColor("#A7F3D0"), 10f);
            this.syncTitle.setTextColor(Color.parseColor("#065F46"));
            this.syncSubtitle.setTextColor(Color.parseColor("#047857"));
            this.syncTitle.setText("Dati sincronizzati");
            this.syncSubtitle.setText("Ultima sync: " + lastSync);
            this.btnSync.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        this.c = getContext();
        this.mainActivity = (MainActivity) getActivity();
        this.sharedPref = new SharedPref(this.c);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);

        this.syncBanner = (LinearLayout) view.findViewById(R.id.home_sync_banner);
        this.syncTitle = (TextView) view.findViewById(R.id.home_sync_title);
        this.syncSubtitle = (TextView) view.findViewById(R.id.home_sync_subtitle);
        this.btnSync = (TextView) view.findViewById(R.id.home_btn_sync);

        this.boxOrdiniCoda = (LinearLayout) view.findViewById(R.id.home_box_ordini_coda);
        this.valoreOrdiniCoda = (TextView) view.findViewById(R.id.home_coda_valore);
        this.progressOrdiniCoda = (ProgressBar) view.findViewById(R.id.home_coda_progress);
        this.prioritaOrdiniCoda = (TextView) view.findViewById(R.id.home_coda_priorita);
        this.dailyProgressLabel = (TextView) view.findViewById(R.id.home_daily_progress_label);
        this.dailyProgressBar = (ProgressBar) view.findViewById(R.id.home_daily_progress_bar);

        this.gridRow1 = (LinearLayout) view.findViewById(R.id.home_grid_row_1);
        this.gridRow2 = (LinearLayout) view.findViewById(R.id.home_grid_row_2);

        this.boxOrdiniCompletati = (LinearLayout) view.findViewById(R.id.home_box_ordini_completati);
        this.valoreOrdiniCompletati = (TextView) view.findViewById(R.id.home_completati_valore);
        this.subOrdiniCompletati = (TextView) view.findViewById(R.id.home_completati_sub);
        this.progressOrdiniCompletati = (ProgressBar) view.findViewById(R.id.home_completati_progress);

        this.boxUbicazioni = (LinearLayout) view.findViewById(R.id.home_box_ubicazioni);
        this.valoreUbicazioni = (TextView) view.findViewById(R.id.home_ubicazioni_valore);
        this.progressUbicazioni = (ProgressBar) view.findViewById(R.id.home_ubicazioni_progress);

        this.boxListe = (LinearLayout) view.findViewById(R.id.home_box_liste);
        this.valoreListe = (TextView) view.findViewById(R.id.home_liste_valore);
        this.progressListe = (ProgressBar) view.findViewById(R.id.home_liste_progress);

        this.boxProdotti = (LinearLayout) view.findViewById(R.id.home_box_prodotti);

        this.kpiFooter = (LinearLayout) view.findViewById(R.id.home_kpi_footer);
        this.operatorNameView = (TextView) view.findViewById(R.id.home_operator_name);
        this.operatorStatsView = (TextView) view.findViewById(R.id.home_operator_stats);
        this.appVersionView = (TextView) view.findViewById(R.id.home_app_version);

        // Stile card arrotondate coerenti con Picking Cloud
        int cardBorder = Color.parseColor("#E2E8F0");
        applyCardBackground(this.boxOrdiniCoda, Color.WHITE, cardBorder, 10f);
        applyCardBackground(this.boxOrdiniCompletati, Color.WHITE, cardBorder, 10f);
        applyCardBackground(this.boxUbicazioni, Color.WHITE, cardBorder, 10f);
        applyCardBackground(this.boxListe, Color.WHITE, cardBorder, 10f);
        applyCardBackground(this.boxProdotti, Color.WHITE, cardBorder, 10f);
        applyCardBackground(this.kpiFooter, Color.WHITE, cardBorder, 10f);
        applyCardBackground(this.btnSync, Color.parseColor("#00647b"), 0, 8f);
        applyCardBackground(this.prioritaOrdiniCoda, Color.parseColor("#FFE4E6"), Color.parseColor("#FECDD3"), 12f);
        applyCardBackground(this.appVersionView, Color.parseColor("#F1F5F9"), 0, 6f);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            this.dailyProgressBar.setProgressTintList(ColorStateList.valueOf(Color.parseColor("#059669")));
            this.dailyProgressBar.setProgressBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#E2E8F0")));
        }

        // Info operatore e versione app
        JSONObject auth = this.sharedPref.getAuth();
        String operatorName = "";
        if (auth != null) {
            String nome = auth.optString("nome", auth.optString("Nome", "")).trim();
            String cognome = auth.optString("cognome", auth.optString("Cognome", "")).trim();
            if (!nome.isEmpty() || !cognome.isEmpty()) {
                operatorName = (nome + " " + cognome).trim();
            } else {
                operatorName = auth.optString("ui",
                        auth.optString("username",
                                auth.optString("user",
                                        auth.optString("email", "")))).trim();
            }
        }
        this.operatorNameView.setText(!operatorName.isEmpty() ? ("Operatore: " + operatorName) : "Operatore attivo");
        this.appVersionView.setText("v" + BuildConfig.VERSION_NAME);

        // Permessi utente
        boolean showOrdini = auth == null
                || "1".equals(auth.optString("app_ordini", "0"))
                || "true".equalsIgnoreCase(auth.optString("app_ordini", "false"));
        boolean showUbicazioni = auth != null
                && ("1".equals(auth.optString("app_ubicazioni", "0"))
                        || "true".equalsIgnoreCase(auth.optString("app_ubicazioni", "false")));
        boolean showListe = auth != null
                && ("1".equals(auth.optString("app_liste", "0"))
                        || "true".equalsIgnoreCase(auth.optString("app_liste", "false")));

        this.boxOrdiniCoda.setVisibility(showOrdini ? View.VISIBLE : View.GONE);
        this.boxOrdiniCompletati.setVisibility(showOrdini ? View.VISIBLE : View.GONE);
        this.boxUbicazioni.setVisibility(showUbicazioni ? View.VISIBLE : View.GONE);
        this.boxListe.setVisibility(showListe ? View.VISIBLE : View.GONE);

        if (!showOrdini && !showUbicazioni) {
            this.gridRow1.setVisibility(View.GONE);
        } else {
            this.gridRow1.setVisibility(View.VISIBLE);
            if (!showOrdini) {
                ((LinearLayout.LayoutParams) this.boxUbicazioni.getLayoutParams()).setMarginStart(0);
            } else if (!showUbicazioni) {
                ((LinearLayout.LayoutParams) this.boxOrdiniCompletati.getLayoutParams()).setMarginEnd(0);
            }
        }
        if (!showListe) {
            ((LinearLayout.LayoutParams) this.boxProdotti.getLayoutParams()).setMarginStart(0);
        }

        // Click listeners
        View.OnClickListener openSyncListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HomeFragment.this.c.startActivity(new Intent(HomeFragment.this.c, SyncActivity.class));
            }
        };
        this.syncBanner.setOnClickListener(openSyncListener);
        this.btnSync.setOnClickListener(openSyncListener);
        this.boxOrdiniCompletati.setOnClickListener(openSyncListener);

        this.boxOrdiniCoda.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(HomeFragment.this.c, OrdiniActivity.class);
                i.putExtra(OrdiniActivity.STATO_KEY, OrdiniActivity.STATO_CODA);
                HomeFragment.this.c.startActivity(i);
            }
        });
        this.boxUbicazioni.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HomeFragment.this.c.startActivity(new Intent(HomeFragment.this.c, UbicazioneActivity.class));
            }
        });
        this.boxListe.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HomeFragment.this.c.startActivity(new Intent(HomeFragment.this.c, ListeActivity.class));
            }
        });
        this.boxProdotti.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HomeFragment.this.c.startActivity(new Intent(HomeFragment.this.c, ProdottiActivity.class));
            }
        });

        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        new Carica().execute();
    }
}
