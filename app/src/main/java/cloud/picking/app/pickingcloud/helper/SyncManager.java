package cloud.picking.app.pickingcloud.helper;

import android.content.Context;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.error.VolleyError;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import cloud.picking.app.pickingcloud.model.Collo;
import cloud.picking.app.pickingcloud.model.DaRiassortire;
import cloud.picking.app.pickingcloud.model.Lista;
import cloud.picking.app.pickingcloud.model.Ordine;
import cloud.picking.app.pickingcloud.model.Prodotto;
import cloud.picking.app.pickingcloud.model.Ubicazione;
import cloud.picking.app.pickingcloud.model.UbicazioneTemporanea;

/**
 * Gestore centralizzato delle fasi di sincronizzazione (ordini e sync completa):
 * - Timeout e retry calibrati per tipo di richiesta (eliminato il default Volley da 2.5s)
 * - Upload a batch (10 ordini) con smarcamento incrementale di ogni batch confermato
 * - Protezione conflitti Soluzione 2 per ordini parziali/abbandonati (pre-check download + merge max)
 * - Scrittura su disco e parsing su thread in background (no blocchi sul main thread)
 * - Protezione contro avvii paralleli sovrapposti
 */
public class SyncManager {
    private static final String TAG = "SyncManager";
    private static final String JSON_PARAM = "json";

    public static final int UPLOAD_BATCH_SIZE = 10;
    public static final int TIMEOUT_UPLOAD_MS = 20000;
    public static final int TIMEOUT_DOWNLOAD_ORDERS_MS = 25000;
    public static final int TIMEOUT_DOWNLOAD_FULL_MS = 60000;
    public static final int MAX_RETRIES = 1;

    private static final AtomicBoolean syncInProgress = new AtomicBoolean(false);
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    public enum Stage {
        NO_CONNECTION,
        BUSY,
        PRECHECK,
        UPLOAD,
        DOWNLOAD,
        SAVE
    }

    public static class SyncResult {
        public final boolean uploadPerformed;
        public final boolean downloadSucceeded;
        public final int discardedStaleOpenOrders;
        public final String lastSync;

        public SyncResult(boolean uploadPerformed, boolean downloadSucceeded, int discardedStaleOpenOrders, String lastSync) {
            this.uploadPerformed = uploadPerformed;
            this.downloadSucceeded = downloadSucceeded;
            this.discardedStaleOpenOrders = discardedStaleOpenOrders;
            this.lastSync = lastSync;
        }
    }

    public static class SyncError {
        public final Stage stage;
        public final boolean uploadSucceeded;
        public final VolleyError volleyError;

        public SyncError(Stage stage, boolean uploadSucceeded, VolleyError volleyError) {
            this.stage = stage;
            this.uploadSucceeded = uploadSucceeded;
            this.volleyError = volleyError;
        }
    }

    public interface SyncCallback {
        void onSuccess(SyncResult result);
        void onError(SyncError error);
    }

    public static boolean isSyncRunning() {
        return syncInProgress.get();
    }

    public static void syncOrders(Context context, SyncCallback callback) {
        startSync(context, false, callback);
    }

    public static void syncFull(Context context, SyncCallback callback) {
        startSync(context, true, callback);
    }

    private static void startSync(Context context, boolean fullSync, final SyncCallback callback) {
        if (context == null) {
            return;
        }
        if (!Utils.isConnected(context)) {
            postError(callback, new SyncError(Stage.NO_CONNECTION, false, null));
            return;
        }
        if (!syncInProgress.compareAndSet(false, true)) {
            postError(callback, new SyncError(Stage.BUSY, false, null));
            return;
        }
        new SyncSession(context, fullSync, callback).start();
    }

    private static void postSuccess(final SyncCallback callback, final SyncResult result) {
        if (callback == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onSuccess(result);
            }
        });
    }

    private static void postError(final SyncCallback callback, final SyncError error) {
        if (callback == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onError(error);
            }
        });
    }

    private static class SyncSession {
        private final Context ajaxContext;
        private final Context appContext;
        private final SharedPref sharedPref;
        private final boolean fullSync;
        private final SyncCallback callback;

        private JSONArray ordersToUpload = new JSONArray();
        private boolean uploadPerformed = false;
        private boolean uploadSucceeded = false;
        private int discardedStaleOpenOrders = 0;

        SyncSession(Context context, boolean fullSync, SyncCallback callback) {
            this.ajaxContext = context;
            this.appContext = context.getApplicationContext();
            this.sharedPref = new SharedPref(this.appContext);
            this.fullSync = fullSync;
            this.callback = callback;
        }

        void start() {
            AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        Ordine ordineModel = new Ordine(sharedPref).load();
                        final boolean hasOpenUpdated = ordineModel.hasOpenUpdatedOrders();
                        if (hasOpenUpdated) {
                            Log.d(TAG, "Trovati ordini aperti modificati: avvio pre-check download ordini");
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    runPrecheckDownload();
                                }
                            });
                            return;
                        }

                        ordersToUpload = ordineModel.getDaSincronizzare();
                        final boolean needsUpload = fullSync
                                || ordersToUpload.length() > 0
                                || sharedPref.hasColliUpdated();
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (needsUpload) {
                                    runUploadBatch(0, true);
                                } else {
                                    runDownload();
                                }
                            }
                        });
                    } catch (Throwable t) {
                        Log.e(TAG, "Errore preparazione sync: " + t.getMessage(), t);
                        finishError(Stage.SAVE, false, null);
                    }
                }
            });
        }

        /**
         * Soluzione 2: scarica gli ordini correnti dal server PRIMA di inviare eventuali ordini
         * parziali/abbandonati (StatoOrdine == "0"), scartando quelli già chiusi altrove ed evitando
         * sovrascritture al ribasso.
         */
        private void runPrecheckDownload() {
            JSONObject payload = new JSONObject();
            try {
                JSONArray anagrafiche = new JSONArray();
                anagrafiche.put(Api.ORDINI);
                payload.put(Api.ANAGRAFICHE, anagrafiche);
            } catch (JSONException e) {
                e.printStackTrace();
            }

            Ajax req = new Ajax(ajaxContext, Api.download(), new Ajax.Callback() {
                @Override
                public void onResponse(final JSONObject response) {
                    if (!response.optBoolean(Api.RESPONSE, false)) {
                        finishError(Stage.PRECHECK, false, null);
                        return;
                    }
                    AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                JSONArray serverOrdini = response.optJSONArray(Api.ORDINI);
                                if (serverOrdini == null) {
                                    serverOrdini = new JSONArray();
                                }
                                Ordine ordineModel = new Ordine(sharedPref).load();
                                Ordine.ReconcileResult reconciled = ordineModel.reconcileOpenOrdersWithServer(serverOrdini);
                                ordersToUpload = reconciled.ordersToUpload;
                                discardedStaleOpenOrders = reconciled.discardedStaleOpenCount;

                                if (discardedStaleOpenOrders > 0) {
                                    Log.e(TAG, "Pre-check: scartati " + discardedStaleOpenOrders + " ordini aperti già chiusi sul server");
                                }

                                final boolean needsUpload = fullSync
                                        || ordersToUpload.length() > 0
                                        || sharedPref.hasColliUpdated();

                                if (!needsUpload) {
                                    // Fast-path: nulla da inviare dopo il pre-check, applichiamo subito questo download
                                    applyDownloadResponseOnBg(response, true);
                                    finishSuccess();
                                    return;
                                }

                                mainHandler.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        runUploadBatch(0, true);
                                    }
                                });
                            } catch (Throwable t) {
                                Log.e(TAG, "Errore elaborazione pre-check: " + t.getMessage(), t);
                                finishError(Stage.PRECHECK, false, null);
                            }
                        }
                    });
                }
            }, new Ajax.ErrorCallback() {
                @Override
                public void onError(VolleyError error) {
                    Log.e(TAG, "Errore rete pre-check download");
                    finishError(Stage.PRECHECK, false, error);
                }
            });

            req.addStringParam(JSON_PARAM, payload.toString());
            req.setRetryPolicy(new DefaultRetryPolicy(TIMEOUT_DOWNLOAD_ORDERS_MS, MAX_RETRIES, 1.0f));
            req.setShouldCache(false);
            VolleyController.getInstance(appContext).addToRequestQueue(req);
        }

        private void runUploadBatch(final int startIndex, final boolean isFirstCall) {
            AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        final JSONObject payload = new JSONObject();
                        final JSONArray anagrafiche = new JSONArray();
                        final List<String> batchIds = new ArrayList<>();

                        if (isFirstCall && fullSync) {
                            UbicazioneTemporanea ubiModel = new UbicazioneTemporanea(sharedPref).load();
                            payload.put(Api.UBICAZIONI_TEMPORANEE, ubiModel.getForSync());
                            anagrafiche.put(Api.UBICAZIONI);

                            Lista listaModel = new Lista(sharedPref);
                            listaModel.load();
                            payload.put(Api.LISTE, listaModel.getForSync());
                            anagrafiche.put(Api.LISTE);

                            DaRiassortire daRiassortireModel = new DaRiassortire(sharedPref).load();
                            payload.put(Api.DA_RIASSORTIRE, daRiassortireModel.get());
                            anagrafiche.put(Api.DA_RIASSORTIRE);
                        }

                        int totalOrders = ordersToUpload != null ? ordersToUpload.length() : 0;
                        int endIndex = startIndex;
                        if (totalOrders > 0 && startIndex < totalOrders) {
                            endIndex = Math.min(startIndex + UPLOAD_BATCH_SIZE, totalOrders);
                            JSONArray batchOrdini = new JSONArray();
                            JSONObject batchColli = new JSONObject();
                            Collo colloModel = new Collo(sharedPref).load();
                            JSONObject allColli = colloModel.get();
                            for (int i = startIndex; i < endIndex; i++) {
                                JSONObject ordObj = ordersToUpload.optJSONObject(i);
                                if (ordObj == null) {
                                    continue;
                                }
                                batchOrdini.put(ordObj);
                                String ido = ordObj.optString("ido", "");
                                if (!ido.isEmpty()) {
                                    batchIds.add(ido);
                                    if (allColli != null && allColli.has(ido)) {
                                        batchColli.put(ido, allColli.get(ido));
                                    }
                                }
                            }
                            payload.put(Api.ORDINI, batchOrdini);
                            payload.put(Api.COLLI, batchColli);
                            anagrafiche.put(Api.ORDINI);
                        } else if (isFirstCall && sharedPref.hasColliUpdated()) {
                            Collo colloModel = new Collo(sharedPref).load();
                            payload.put(Api.COLLI, colloModel.get());
                            anagrafiche.put(Api.ORDINI);
                        }

                        payload.put(Api.ANAGRAFICHE, anagrafiche);
                        final int nextIndex = endIndex;
                        final int finalTotal = totalOrders;
                        final String payloadStr = payload.toString();

                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                sendUploadBatchRequest(payloadStr, batchIds, isFirstCall, nextIndex, finalTotal);
                            }
                        });
                    } catch (Throwable t) {
                        Log.e(TAG, "Errore costruzione batch upload: " + t.getMessage(), t);
                        finishError(Stage.UPLOAD, false, null);
                    }
                }
            });
        }

        private void sendUploadBatchRequest(String payloadStr, final List<String> batchIds, final boolean isFirstCall, final int nextIndex, final int totalOrders) {
            uploadPerformed = true;
            Ajax req = new Ajax(ajaxContext, Api.sync(), new Ajax.Callback() {
                @Override
                public void onResponse(final JSONObject response) {
                    if (!response.optBoolean(Api.RESPONSE, false)) {
                        finishError(Stage.UPLOAD, false, null);
                        return;
                    }
                    AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                sharedPref.setLicense(response.optJSONObject(Api.LICENSE));
                                sharedPref.applyServerDailyStats(response.optJSONObject("stats_oggi"));

                                String lastSync = response.optString(Api.ULTIMA_SINCRONIZZAZIONE, "");
                                if (!lastSync.isEmpty()) {
                                    sharedPref.lastSync(lastSync);
                                }

                                if (isFirstCall && fullSync) {
                                    JSONObject listeObj = response.optJSONObject(Api.LISTE);
                                    new Lista(sharedPref).mergeAfterSync(listeObj);
                                }

                                // Smarcamento incrementale del batch confermato dal server
                                if (!batchIds.isEmpty()) {
                                    new Ordine(sharedPref).markBatchSynced(batchIds);
                                }

                                if (nextIndex < totalOrders) {
                                    mainHandler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            runUploadBatch(nextIndex, false);
                                        }
                                    });
                                } else {
                                    uploadSucceeded = true;
                                    if (sharedPref.hasColliUpdated() && new Ordine(sharedPref).getUnsyncedOrderIds().isEmpty()) {
                                        sharedPref.setColliUpdated(false);
                                    }
                                    mainHandler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            runDownload();
                                        }
                                    });
                                }
                            } catch (Throwable t) {
                                Log.e(TAG, "Errore post-upload batch: " + t.getMessage(), t);
                                finishError(Stage.SAVE, false, null);
                            }
                        }
                    });
                }
            }, new Ajax.ErrorCallback() {
                @Override
                public void onError(VolleyError error) {
                    Log.e(TAG, "Errore rete upload batch");
                    finishError(Stage.UPLOAD, false, error);
                }
            });

            req.addStringParam(JSON_PARAM, payloadStr);
            req.setRetryPolicy(new DefaultRetryPolicy(TIMEOUT_UPLOAD_MS, MAX_RETRIES, 1.0f));
            req.setShouldCache(false);
            VolleyController.getInstance(appContext).addToRequestQueue(req);
        }

        private void runDownload() {
            JSONObject payload = new JSONObject();
            try {
                JSONArray anagrafiche = new JSONArray();
                if (fullSync) {
                    anagrafiche.put(Api.PRODOTTI);
                    anagrafiche.put(Api.UBICAZIONI);
                }
                anagrafiche.put(Api.ORDINI);
                payload.put(Api.ANAGRAFICHE, anagrafiche);
            } catch (JSONException e) {
                e.printStackTrace();
            }

            Ajax req = new Ajax(ajaxContext, Api.download(), new Ajax.Callback() {
                @Override
                public void onResponse(final JSONObject response) {
                    if (!response.optBoolean(Api.RESPONSE, false)) {
                        finishError(Stage.DOWNLOAD, uploadSucceeded, null);
                        return;
                    }
                    AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                applyDownloadResponseOnBg(response, false);
                                finishSuccess();
                            } catch (Throwable t) {
                                Log.e(TAG, "Errore salvataggio download: " + t.getMessage(), t);
                                finishError(Stage.DOWNLOAD, uploadSucceeded, null);
                            }
                        }
                    });
                }
            }, new Ajax.ErrorCallback() {
                @Override
                public void onError(VolleyError error) {
                    Log.e(TAG, "Errore rete download");
                    finishError(Stage.DOWNLOAD, uploadSucceeded, error);
                }
            });

            int timeoutMs = fullSync ? TIMEOUT_DOWNLOAD_FULL_MS : TIMEOUT_DOWNLOAD_ORDERS_MS;
            req.addStringParam(JSON_PARAM, payload.toString());
            req.setRetryPolicy(new DefaultRetryPolicy(timeoutMs, MAX_RETRIES, 1.0f));
            req.setShouldCache(false);
            VolleyController.getInstance(appContext).addToRequestQueue(req);
        }

        private void applyDownloadResponseOnBg(JSONObject response, boolean fromPrecheckShortcut) throws Exception {
            sharedPref.setLicense(response.optJSONObject(Api.LICENSE));
            sharedPref.applyServerDailyStats(response.optJSONObject("stats_oggi"));
            sharedPref.isFirstSyncPerformed(true);

            String serverLastSync = response.optString(Api.ULTIMA_SINCRONIZZAZIONE, "");
            if (!serverLastSync.isEmpty()) {
                sharedPref.lastSync(serverLastSync);
            } else if (!uploadPerformed || fromPrecheckShortcut) {
                String nowFormatted = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ITALY).format(new Date());
                sharedPref.lastSync(nowFormatted);
            }

            if (fullSync && !fromPrecheckShortcut) {
                JSONArray prodotti = response.optJSONArray(Api.PRODOTTI);
                if (prodotti == null) {
                    prodotti = new JSONArray();
                }
                Prodotto prodottoModel = new Prodotto(sharedPref);
                Utils.writeToFile(prodottoModel.getPath(), prodotti.toString());
                prodottoModel.reload();

                JSONArray daRiassortire = response.optJSONArray(Api.DA_RIASSORTIRE);
                if (daRiassortire == null) {
                    daRiassortire = new JSONArray();
                }
                DaRiassortire daRiassortireModel = new DaRiassortire(sharedPref);
                Utils.createFile(daRiassortireModel.getPath());
                Utils.writeToFile(daRiassortireModel.getPath(), daRiassortire.toString());
                daRiassortireModel.reload();

                JSONArray ubicazioni = response.optJSONArray(Api.UBICAZIONI);
                if (ubicazioni == null) {
                    ubicazioni = new JSONArray();
                }
                Utils.writeToFile(new Ubicazione(sharedPref).getPath(), ubicazioni.toString());
                new UbicazioneTemporanea(sharedPref).clear();
            }

            JSONArray ordini = response.optJSONArray(Api.ORDINI);
            if (ordini == null) {
                ordini = new JSONArray();
            }
            Ordine ordineModel = new Ordine(sharedPref);
            ordineModel.applyServerDownloadSafely(ordini);

            JSONObject colliObj = response.optJSONObject(Api.COLLI);
            Set<String> preserveOrderIds = ordineModel.getUnsyncedOrderIds();
            new Collo(sharedPref).applyServerDownloadSafely(colliObj, preserveOrderIds);
        }

        private void finishSuccess() {
            syncInProgress.set(false);
            postSuccess(callback, new SyncResult(
                    uploadPerformed,
                    true,
                    discardedStaleOpenOrders,
                    sharedPref.lastSync()
            ));
        }

        private void finishError(Stage stage, boolean uploadWasOk, VolleyError error) {
            syncInProgress.set(false);
            postError(callback, new SyncError(stage, uploadWasOk, error));
        }
    }
}
