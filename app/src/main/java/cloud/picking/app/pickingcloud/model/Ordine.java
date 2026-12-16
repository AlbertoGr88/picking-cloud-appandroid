package cloud.picking.app.pickingcloud.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.UpdatesTracker;
import cloud.picking.app.pickingcloud.helper.Utils;

public class Ordine {
    private static final String FILE_NAME = "ordini.json";
    private static final String TAG = "Ordine";
    private static JSONArray ordini = null;
    private SharedPref sharedPref;

    public static class ReconcileResult {
        public final JSONArray ordersToUpload;
        public final int discardedStaleOpenCount;
        public final int mergedOpenCount;

        public ReconcileResult(JSONArray ordersToUpload, int discardedStaleOpenCount, int mergedOpenCount) {
            this.ordersToUpload = ordersToUpload;
            this.discardedStaleOpenCount = discardedStaleOpenCount;
            this.mergedOpenCount = mergedOpenCount;
        }
    }

    public static boolean isOrderClosed(JSONObject item) {
        if (item == null) {
            return false;
        }
        String stato = item.has("StatoOrdine") ? item.optString("StatoOrdine", "0") : item.optString("cmp", "0");
        return "1".equals(stato);
    }

    public static boolean isOrderUpdated(JSONObject item) {
        if (item == null) {
            return false;
        }
        String upd = item.has("updated") ? item.optString("updated", "0") : item.optString("mod", "0");
        return "1".equals(upd);
    }

    private static float parseFloatSafe(String raw) {
        if (raw == null) {
            return 0.0f;
        }
        String clean = raw.trim().replace(',', '.');
        return Utils.isFloat(clean) ? Utils.floatRound(Float.parseFloat(clean), 3) : 0.0f;
    }

    private static String getLineId(JSONObject riga) {
        if (riga == null) {
            return "";
        }
        return riga.has("IdRigaOrdine") ? riga.optString("IdRigaOrdine", "") : riga.optString("IdRiga", "");
    }

    private static JSONArray getLinesArray(JSONObject order) {
        if (order == null) {
            return null;
        }
        return order.has("prodotti") ? order.optJSONArray("prodotti") : order.optJSONArray("prd");
    }

    private static JSONObject cloneJsonObject(JSONObject source) {
        if (source == null) {
            return null;
        }
        try {
            return new JSONObject(source.toString());
        } catch (JSONException e) {
            e.printStackTrace();
            return source;
        }
    }

    private static class OpenMergeOutcome {
        final JSONObject mergedOrder;
        final boolean hasGenuineProgress;

        OpenMergeOutcome(JSONObject mergedOrder, boolean hasGenuineProgress) {
            this.mergedOrder = mergedOrder;
            this.hasGenuineProgress = hasGenuineProgress;
        }
    }

    private static OpenMergeOutcome mergeOpenOrderWithServer(JSONObject localOrder, JSONObject serverOrder) {
        JSONObject merged = cloneJsonObject(serverOrder);
        if (merged == null) {
            return new OpenMergeOutcome(cloneJsonObject(localOrder), true);
        }
        boolean hasGenuineProgress = false;
        try {
            JSONArray localLines = getLinesArray(localOrder);
            Map<String, JSONObject> localLinesById = new HashMap<>();
            if (localLines != null) {
                for (int i = 0; i < localLines.length(); i++) {
                    JSONObject lr = localLines.optJSONObject(i);
                    if (lr != null) {
                        String idRiga = getLineId(lr);
                        if (!idRiga.isEmpty()) {
                            localLinesById.put(idRiga, lr);
                        }
                    }
                }
            }

            String linesKey = merged.has("prodotti") ? "prodotti" : (merged.has("prd") ? "prd" : "prodotti");
            JSONArray serverLines = merged.optJSONArray(linesKey);
            if (serverLines != null) {
                for (int i = 0; i < serverLines.length(); i++) {
                    JSONObject sr = serverLines.optJSONObject(i);
                    if (sr == null) {
                        continue;
                    }
                    String idRiga = getLineId(sr);
                    JSONObject lr = localLinesById.get(idRiga);
                    if (lr == null) {
                        continue;
                    }
                    float serverScan = parseFloatSafe(sr.optString("Scannerizzato", "0"));
                    float localScan = parseFloatSafe(lr.optString("Scannerizzato", "0"));
                    float mergedScan = Utils.floatRound(Math.max(serverScan, localScan), 3);
                    if (mergedScan > serverScan + 0.0005f) {
                        sr.put("Scannerizzato", String.valueOf(mergedScan));
                        sr.put("updated", "1");
                        String forzaScan = lr.optString("forza_scan", "");
                        if (!forzaScan.isEmpty()) {
                            sr.put("forza_scan", forzaScan);
                        }
                        serverLines.put(i, sr);
                        hasGenuineProgress = true;
                    } else if (sr.has("updated")) {
                        sr.put("updated", "0");
                        serverLines.put(i, sr);
                    }
                }
                merged.put(linesKey, serverLines);
            }

            String localColli = localOrder.optString("NumeroColli", "").trim();
            String serverColli = serverOrder.optString("NumeroColli", "").trim();
            if (!localColli.isEmpty() && !"0".equals(localColli) && !localColli.equals(serverColli)) {
                merged.put("NumeroColli", localColli);
                hasGenuineProgress = true;
            }

            String localNote = localOrder.optString("Note", "").trim();
            String serverNote = serverOrder.optString("Note", "").trim();
            if (!localNote.isEmpty() && !localNote.equals(serverNote)) {
                merged.put("Note", localNote);
                hasGenuineProgress = true;
            }

            if (localOrder.has("modalita_prelievo")) {
                merged.put("modalita_prelievo", localOrder.optInt("modalita_prelievo", -1));
            }

            merged.put("StatoOrdine", "0");
            merged.put("updated", hasGenuineProgress ? "1" : "0");
            if (merged.has("mod")) {
                merged.put("mod", hasGenuineProgress ? "1" : "0");
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        return new OpenMergeOutcome(merged, hasGenuineProgress);
    }

    public Ordine(SharedPref sharedPref) {
        this.sharedPref = sharedPref;
    }

    public boolean aggiornaOrdine(String ido, String idRiga, String scannerizzato) {
        return aggiornaOrdine(ido, idRiga, scannerizzato, "0");
    }

    public boolean aggiornaOrdine(String ido, String idRiga, String scannerizzato, String forzaScan) {
        boolean updated = false;
        if (ordini == null) {
            load();
        }
        int i = 0;
        while (true) {
            if (i >= ordini.length()) {
                break;
            }
            try {
                JSONObject ordine = ordini.getJSONObject(i);
                if (ordine.getString("ido").equals(ido)) {
                    JSONArray prd = ordine.optJSONArray("prodotti");
                    if (prd == null) {
                        prd = ordine.optJSONArray("prd");
                    }
                    if (prd == null) {
                        prd = new JSONArray();
                    }
                    boolean allLinesCompleted = true;
                    for (int j = 0; j < prd.length(); j++) {
                        JSONObject riga = prd.getJSONObject(j);
                        String rigaId = riga.has("IdRigaOrdine") ? riga.optString("IdRigaOrdine") : riga.optString("IdRiga");
                        if (rigaId.equals(idRiga)) {
                            String prevRaw = riga.optString("Scannerizzato", "0").replace(',', '.');
                            float prevVal = Utils.isFloat(prevRaw) ? Utils.floatRound(Float.parseFloat(prevRaw), 3) : 0.0f;
                            String cleanScan = scannerizzato != null ? scannerizzato.replace(',', '.') : "0";
                            float scanVal = Utils.isFloat(cleanScan) ? Utils.floatRound(Float.parseFloat(cleanScan), 3) : 0.0f;
                            float delta = Utils.floatRound(scanVal - prevVal, 3);
                            if (delta > 0.0f && this.sharedPref != null) {
                                this.sharedPref.recordPickDeltaToday(ido, idRiga, delta);
                            }
                            riga.put("Scannerizzato", String.valueOf(scanVal));
                            riga.put("updated", "1");
                            if (forzaScan != null && !forzaScan.isEmpty()) {
                                riga.put("forza_scan", forzaScan);
                            }
                            prd.put(j, riga);
                        }
                        float qty = Float.parseFloat(riga.optString("Qty", "0").replace(',', '.'));
                        float scan = Float.parseFloat(riga.optString("Scannerizzato", "0").replace(',', '.'));
                        if (Utils.floatRound(qty, 3) > Utils.floatRound(scan, 3)) {
                            allLinesCompleted = false;
                        }
                    }
                    ordine.put("prodotti", prd);
                    ordine.put("updated", "1");
                    // L'ordine passa a StatoOrdine = "1" solo con chiudiOrdine();
                    // se era già chiuso resta "1", altrimenti durante il picking resta in coda ("0").
                    if (!"1".equals(ordine.optString("StatoOrdine", "0"))) {
                        ordine.put("StatoOrdine", "0");
                    }
                    ordini.put(i, ordine);
                    updated = true;
                    break;
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
            i++;
        }
        if (updated) {
            try {
                UpdatesTracker.refreshOrdiniActivity();
                Utils.writeToFile(getPath(), ordini.toString());
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return updated;
    }

    public boolean aggiornaNumeroColli(String ido, String numeroColli) {
        boolean updated = false;
        if (ordini == null) {
            load();
        }
        for (int i = 0; i < ordini.length(); i++) {
            try {
                JSONObject ordine = ordini.getJSONObject(i);
                if (ordine.getString("ido").equals(ido)) {
                    ordine.put("NumeroColli", numeroColli);
                    ordine.put("updated", "1");
                    ordini.put(i, ordine);
                    updated = true;
                    break;
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        if (updated) {
            try {
                UpdatesTracker.needToRefreshOrdiniActivity();
                UpdatesTracker.refreshOrdiniActivity();
                Utils.writeToFile(getPath(), ordini.toString());
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return updated;
    }

    public boolean chiudiOrdine(String ido, String numeroColli, String note) {
        boolean updated = false;
        if (ordini == null) {
            load();
        }
        int i = 0;
        while (true) {
            if (i >= ordini.length()) {
                break;
            }
            try {
                JSONObject ordine = ordini.getJSONObject(i);
                if (ordine.getString("ido").equals(ido)) {
                    ordine.put("NumeroColli", numeroColli);
                    ordine.put("Note", note);
                    ordine.put("StatoOrdine", "1");
                    ordine.put("updated", "1");
                    java.util.Date now = new java.util.Date();
                    ordine.put("DataChiusura", new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ITALY).format(now));
                    ordine.put("OraChiusura", new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ITALY).format(now));
                    ordini.put(i, ordine);
                    updated = true;
                    break;
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
            i++;
        }
        if (updated) {
            if (this.sharedPref != null) {
                this.sharedPref.recordOrderCompletedToday(ido);
            }
            try {
                Utils.writeToFile(getPath(), ordini.toString());
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return updated;
    }

    public JSONArray get() {
        if (ordini == null) {
            load();
        }
        return ordini;
    }

    public JSONObject getById(String idOrdine) {
        if (ordini == null) {
            load();
        }
        for (int i = 0; i < ordini.length(); i++) {
            try {
                JSONObject item = ordini.getJSONObject(i);
                if (item.getString("ido").equals(idOrdine)) {
                    return item;
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        return null;
    }

    public JSONArray getByNumero(ArrayList<String> numeri) {
        if (ordini == null) {
            load();
        }
        JSONArray result = new JSONArray();
        for (int i = 0; i < ordini.length(); i++) {
            try {
                JSONObject item = ordini.getJSONObject(i);
                if (numeri.contains(item.getString("ido"))) {
                    result.put(item);
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        return result;
    }

    public JSONArray getCoda() {
        if (ordini == null) {
            load();
        }
        JSONArray result = new JSONArray();
        for (int i = 0; i < ordini.length(); i++) {
            try {
                JSONObject item = ordini.getJSONObject(i);
                String stato = item.has("StatoOrdine") ? item.optString("StatoOrdine", "0") : item.optString("cmp", "0");
                if ("0".equals(stato)) {
                    result.put(item);
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        return result;
    }

    public JSONArray getCompletati() {
        if (ordini == null) {
            load();
        }
        JSONArray result = new JSONArray();
        for (int i = 0; i < ordini.length(); i++) {
            try {
                JSONObject item = ordini.getJSONObject(i);
                String stato = item.has("StatoOrdine") ? item.optString("StatoOrdine", "0") : item.optString("cmp", "0");
                if ("1".equals(stato)) {
                    result.put(item);
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        return result;
    }

    public JSONArray getDaSincronizzare() {
        if (ordini == null) {
            load();
        }
        JSONArray result = new JSONArray();
        for (int i = 0; i < ordini.length(); i++) {
            try {
                JSONObject item = ordini.getJSONObject(i);
                String upd = item.has("updated") ? item.optString("updated", "0") : item.optString("mod", "0");
                if ("1".equals(upd)) {
                    result.put(item);
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        return result;
    }

    public boolean getDaSincronizzareRemove(ArrayList<String> idOrdini) {
        if (idOrdini == null || idOrdini.isEmpty()) {
            return false;
        }
        if (ordini == null) {
            load();
        }
        JSONArray filtered = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < ordini.length(); i++) {
            try {
                JSONObject item = ordini.getJSONObject(i);
                String ido = item.optString("ido", "");
                String stato = item.has("StatoOrdine") ? item.optString("StatoOrdine", "0") : item.optString("cmp", "0");
                if (idOrdini.contains(ido) && "1".equals(stato)) {
                    removed = true;
                } else {
                    filtered.put(item);
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        if (removed) {
            ordini = filtered;
            try {
                UpdatesTracker.needToRefreshOrdiniActivity();
                Utils.writeToFile(getPath(), ordini.toString());
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return removed;
    }

    public boolean hasOpenUpdatedOrders() {
        synchronized (Ordine.class) {
            if (ordini == null) {
                load();
            }
            for (int i = 0; i < ordini.length(); i++) {
                JSONObject item = ordini.optJSONObject(i);
                if (item != null && isOrderUpdated(item) && !isOrderClosed(item)) {
                    return true;
                }
            }
            return false;
        }
    }

    public Set<String> getUnsyncedOrderIds() {
        synchronized (Ordine.class) {
            if (ordini == null) {
                load();
            }
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < ordini.length(); i++) {
                JSONObject item = ordini.optJSONObject(i);
                if (item != null && isOrderUpdated(item)) {
                    String ido = item.optString("ido", "");
                    if (!ido.isEmpty()) {
                        ids.add(ido);
                    }
                }
            }
            return ids;
        }
    }

    /**
     * Soluzione 2: prima di inviare ordini aperti/parziali (StatoOrdine == "0"),
     * li confronta con la lista ordini appena scaricata dal server:
     * - se un ordine aperto locale non è più aperto sul server (già chiuso da un altro terminale),
     *   viene scartato localmente e NON inviato;
     * - se è ancora aperto sul server, fonde le righe con max(server, locale) evitando
     *   di sovrascrivere al ribasso eventuali quantità già prelevate altrove.
     * Gli ordini chiusi esplicitamente su questo terminale (StatoOrdine == "1") restano sempre in coda upload.
     */
    public ReconcileResult reconcileOpenOrdersWithServer(JSONArray serverOrders) {
        synchronized (Ordine.class) {
            if (ordini == null) {
                load();
            }
            Map<String, JSONObject> serverOpenById = new HashMap<>();
            if (serverOrders != null) {
                for (int i = 0; i < serverOrders.length(); i++) {
                    JSONObject so = serverOrders.optJSONObject(i);
                    if (so != null && !isOrderClosed(so)) {
                        String ido = so.optString("ido", "");
                        if (!ido.isEmpty()) {
                            serverOpenById.put(ido, so);
                        }
                    }
                }
            }

            JSONArray nextLocal = new JSONArray();
            JSONArray ordersToUpload = new JSONArray();
            int discardedStaleOpenCount = 0;
            int mergedOpenCount = 0;
            boolean localChanged = false;

            for (int i = 0; i < ordini.length(); i++) {
                JSONObject local = ordini.optJSONObject(i);
                if (local == null) {
                    continue;
                }
                if (!isOrderUpdated(local)) {
                    nextLocal.put(local);
                    continue;
                }
                if (isOrderClosed(local)) {
                    nextLocal.put(local);
                    ordersToUpload.put(cloneJsonObject(local));
                    continue;
                }

                // Ordine aperto/parziale modificato localmente
                String ido = local.optString("ido", "");
                JSONObject serverOpen = serverOpenById.get(ido);
                if (serverOpen == null) {
                    // Non è più aperto sul server (chiuso/evaso da un altro terminale) -> scarta!
                    discardedStaleOpenCount++;
                    localChanged = true;
                } else {
                    OpenMergeOutcome outcome = mergeOpenOrderWithServer(local, serverOpen);
                    nextLocal.put(outcome.mergedOrder);
                    if (outcome.hasGenuineProgress) {
                        ordersToUpload.put(cloneJsonObject(outcome.mergedOrder));
                        mergedOpenCount++;
                    }
                    localChanged = true;
                }
            }

            if (localChanged) {
                ordini = nextLocal;
                try {
                    UpdatesTracker.refreshOrdiniActivity();
                    Utils.writeToFile(getPath(), ordini.toString());
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
            return new ReconcileResult(ordersToUpload, discardedStaleOpenCount, mergedOpenCount);
        }
    }

    /**
     * Marca come sincronizzato un batch di ordini confermati dal server:
     * - rimuove gli ordini chiusi (StatoOrdine == "1");
     * - azzera updated="0" (ordine e righe) per gli ordini aperti/parziali (StatoOrdine == "0").
     */
    public boolean markBatchSynced(List<String> syncedIds) {
        if (syncedIds == null || syncedIds.isEmpty()) {
            return false;
        }
        synchronized (Ordine.class) {
            if (ordini == null) {
                load();
            }
            Set<String> idSet = new HashSet<>(syncedIds);
            JSONArray filtered = new JSONArray();
            boolean changed = false;

            for (int i = 0; i < ordini.length(); i++) {
                JSONObject item = ordini.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String ido = item.optString("ido", "");
                if (!idSet.contains(ido)) {
                    filtered.put(item);
                    continue;
                }
                if (isOrderClosed(item)) {
                    changed = true;
                } else {
                    try {
                        item.put("updated", "0");
                        if (item.has("mod")) {
                            item.put("mod", "0");
                        }
                        JSONArray prd = getLinesArray(item);
                        if (prd != null) {
                            for (int j = 0; j < prd.length(); j++) {
                                JSONObject riga = prd.optJSONObject(j);
                                if (riga != null && riga.has("updated")) {
                                    riga.put("updated", "0");
                                    prd.put(j, riga);
                                }
                            }
                        }
                    } catch (JSONException e) {
                        e.printStackTrace();
                    }
                    filtered.put(item);
                    changed = true;
                }
            }

            if (changed) {
                ordini = filtered;
                try {
                    UpdatesTracker.refreshOrdiniActivity();
                    Utils.writeToFile(getPath(), ordini.toString());
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
            return changed;
        }
    }

    /**
     * Applica in sicurezza gli ordini scaricati dal server:
     * - preserva eventuali ordini chiusi locali ancora non inviati (updated == "1", StatoOrdine == "1");
     * - preserva eventuali ordini aperti locali ancora non inviati solo se sono ancora aperti sul server
     *   (fondendo le righe con max(server, locale)); se risultano già chiusi/rimossi sul server li scarta.
     */
    public boolean applyServerDownloadSafely(JSONArray serverOrders) {
        synchronized (Ordine.class) {
            if (ordini == null) {
                load();
            }
            Map<String, JSONObject> unsyncedClosed = new HashMap<>();
            Map<String, JSONObject> unsyncedOpen = new HashMap<>();
            for (int i = 0; i < ordini.length(); i++) {
                JSONObject local = ordini.optJSONObject(i);
                if (local == null || !isOrderUpdated(local)) {
                    continue;
                }
                String ido = local.optString("ido", "");
                if (ido.isEmpty()) {
                    continue;
                }
                if (isOrderClosed(local)) {
                    unsyncedClosed.put(ido, local);
                } else {
                    unsyncedOpen.put(ido, local);
                }
            }

            JSONArray mergedResult = new JSONArray();
            Set<String> addedIds = new HashSet<>();
            if (serverOrders != null) {
                for (int i = 0; i < serverOrders.length(); i++) {
                    JSONObject serverOrd = serverOrders.optJSONObject(i);
                    if (serverOrd == null) {
                        continue;
                    }
                    String ido = serverOrd.optString("ido", "");
                    if (!ido.isEmpty() && unsyncedClosed.containsKey(ido)) {
                        mergedResult.put(unsyncedClosed.get(ido));
                        addedIds.add(ido);
                    } else if (!ido.isEmpty() && !isOrderClosed(serverOrd) && unsyncedOpen.containsKey(ido)) {
                        OpenMergeOutcome outcome = mergeOpenOrderWithServer(unsyncedOpen.get(ido), serverOrd);
                        mergedResult.put(outcome.mergedOrder);
                        addedIds.add(ido);
                    } else {
                        mergedResult.put(serverOrd);
                        if (!ido.isEmpty()) {
                            addedIds.add(ido);
                        }
                    }
                }
            }

            // Mantieni eventuali ordini chiusi offline che non erano nella risposta server
            for (Map.Entry<String, JSONObject> entry : unsyncedClosed.entrySet()) {
                if (!addedIds.contains(entry.getKey())) {
                    mergedResult.put(entry.getValue());
                }
            }

            ordini = mergedResult;
            try {
                UpdatesTracker.refreshOrdiniActivity();
                Utils.writeToFile(getPath(), ordini.toString());
                return true;
            } catch (IOException e) {
                e.printStackTrace();
                return false;
            }
        }
    }

    public String getPath() {
        return this.sharedPref.getFolderDir() + FILE_NAME;
    }

    public JSONArray getProdottiByIdOrdini(ArrayList<String> idOrdini) {
        return getProdottiByIdOrdini(idOrdini, false);
    }

    public JSONArray getProdottiRaggruppatiByIdOrdini(ArrayList<String> idOrdini) {
        return getProdottiByIdOrdini(idOrdini, true);
    }

    private JSONArray getProdottiByIdOrdini(ArrayList<String> idOrdini, boolean raggruppa) {
        if (ordini == null) {
            load();
        }
        JSONArray ordiniSelezionati = getByNumero(idOrdini);
        List<JSONObject> ordiniList = new ArrayList<>();
        for (int i = 0; i < ordiniSelezionati.length(); i++) {
            JSONObject o = ordiniSelezionati.optJSONObject(i);
            if (o != null) {
                ordiniList.add(o);
            }
        }
        // Ordina gli ordini selezionati per priorità decrescente (10..1, poi 0=senza priorità)
        Collections.sort(ordiniList, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                return Integer.compare(Utils.getOrderPriorityValue(b), Utils.getOrderPriorityValue(a));
            }
        });

        Prodotto prodottoModel = new Prodotto(this.sharedPref);
        JSONArray result = new JSONArray();
        try {
            if (raggruppa && ordiniList.size() > 1) {
                for (int i = 0; i < ordiniList.size(); i++) {
                    JSONObject ordObj = ordiniList.get(i);
                    String ordIdo = ordObj.optString("ido", "");
                    String ordNum = ordObj.optString("IdOrdine", ordIdo);
                    String ordPrio = Utils.getOrderPriorityDisplayLabel(ordObj);
                    String ordColor = ordObj.optString("PrioritaColore", "");
                    String ordCustomer = ordObj.optString("DeliveryName", ordObj.optString("dnm", ""));
                    JSONArray prd = ordObj.has("prodotti") ? ordObj.optJSONArray("prodotti") : ordObj.optJSONArray("prd");
                    if (prd == null) {
                        continue;
                    }
                    for (int j = 0; j < prd.length(); j++) {
                        JSONObject sourceLine = prd.getJSONObject(j);
                        JSONObject lineCopy = new JSONObject(sourceLine.toString());
                        float q = Utils.floatRound(Float.parseFloat(lineCopy.optString("Qty", "0").replace(',', '.')), 3);
                        float s = Utils.floatRound(Float.parseFloat(lineCopy.optString("Scannerizzato", "0").replace(',', '.')), 3);

                        JSONObject splitEntry = new JSONObject();
                        splitEntry.put("ido", ordIdo);
                        splitEntry.put("IdOrdine", ordNum);
                        splitEntry.put("PrioritaLabel", ordPrio);
                        splitEntry.put("PrioritaColore", ordColor);
                        splitEntry.put("DeliveryName", ordCustomer);
                        splitEntry.put("Qty", String.valueOf(q));
                        splitEntry.put("Scannerizzato", String.valueOf(s));

                        int existingIdx = indexProdottoInArray(lineCopy, result);
                        if (existingIdx >= 0) {
                            JSONObject existing = result.getJSONObject(existingIdx);
                            float q1 = Float.parseFloat(existing.optString("Qty", "0").replace(',', '.'));
                            existing.put("Qty", String.valueOf(Utils.floatRound(q1 + q, 3)));

                            float s1 = Float.parseFloat(existing.optString("Scannerizzato", "0").replace(',', '.'));
                            existing.put("Scannerizzato", String.valueOf(Utils.floatRound(s1 + s, 3)));

                            String existingNotes = existing.optString("notes", "").trim();
                            String lineNotes = lineCopy.optString("notes", lineCopy.optString("Notes", "")).trim();
                            if (!lineNotes.isEmpty() && !existingNotes.contains(lineNotes)) {
                                existing.put("notes", existingNotes.isEmpty() ? lineNotes : (existingNotes + " | " + lineNotes));
                            }

                            JSONArray breakdown = existing.optJSONArray("ordini_breakdown");
                            if (breakdown == null) {
                                breakdown = new JSONArray();
                            }
                            breakdown.put(splitEntry);
                            existing.put("ordini_breakdown", breakdown);
                            result.put(existingIdx, existing);
                        } else {
                            lineCopy.put("Qty", String.valueOf(q));
                            lineCopy.put("Scannerizzato", String.valueOf(s));
                            JSONArray breakdown = new JSONArray();
                            breakdown.put(splitEntry);
                            lineCopy.put("ordini_breakdown", breakdown);
                            result.put(lineCopy);
                        }
                    }
                }
            } else if (!ordiniList.isEmpty()) {
                for (int i = 0; i < ordiniList.size(); i++) {
                    JSONObject ordObj = ordiniList.get(i);
                    String ordIdo = ordObj.optString("ido", "");
                    String ordNum = ordObj.optString("IdOrdine", ordIdo);
                    String ordPrio = Utils.getOrderPriorityDisplayLabel(ordObj);
                    String ordColor = ordObj.optString("PrioritaColore", "");
                    String ordCustomer = ordObj.optString("DeliveryName", ordObj.optString("dnm", ""));
                    JSONArray prd = ordObj.has("prodotti") ? ordObj.optJSONArray("prodotti") : ordObj.optJSONArray("prd");
                    if (prd == null) {
                        continue;
                    }
                    for (int j = 0; j < prd.length(); j++) {
                        JSONObject lineCopy = new JSONObject(prd.getJSONObject(j).toString());
                        lineCopy.put("ido", ordIdo);
                        lineCopy.put("IdOrdine", ordNum);
                        lineCopy.put("PrioritaLabel", ordPrio);
                        lineCopy.put("PrioritaColore", ordColor);
                        lineCopy.put("DeliveryName", ordCustomer);
                        float q = Utils.floatRound(Float.parseFloat(lineCopy.optString("Qty", "0").replace(',', '.')), 3);
                        float s = Utils.floatRound(Float.parseFloat(lineCopy.optString("Scannerizzato", "0").replace(',', '.')), 3);
                        lineCopy.put("Qty", String.valueOf(q));
                        lineCopy.put("Scannerizzato", String.valueOf(s));
                        result.put(lineCopy);
                    }
                }
            }

            List<JSONObject> enrichedLines = new ArrayList<>();
            for (int i = 0; i < result.length(); i++) {
                JSONObject item = result.getJSONObject(i);
                JSONObject anagrafica = prodottoModel.getByIdProdotto(item.has("pid") ? item.optString("pid", "") : item.optString("IdProdotto", ""));
                if (anagrafica != null) {
                    if (item.optString("pde", "").isEmpty()) {
                        item.put("pde", anagrafica.optString("pde", ""));
                    }
                    if (item.optString("pub", "").isEmpty()) {
                        item.put("pub", anagrafica.optString("pub", ""));
                    }
                    JSONArray codes = anagrafica.optJSONArray("codes");
                    if (codes != null && codes.length() > 0) {
                        item.put("codes", codes);
                    } else if (!item.has("codes")) {
                        item.put("codes", new JSONArray());
                    }
                } else {
                    if (!item.has("pde")) {
                        item.put("pde", "");
                    }
                    if (!item.has("pub")) {
                        item.put("pub", "");
                    }
                    if (!item.has("codes")) {
                        item.put("codes", new JSONArray());
                    }
                }
                enrichedLines.add(item);
            }

            // Se ci sono più ordini selezionati, ordina globalmente per ubicazione (pub) e poi codice prodotto (pid)
            if (ordiniList.size() > 1) {
                Collections.sort(enrichedLines, new Comparator<JSONObject>() {
                    @Override
                    public int compare(JSONObject a, JSONObject b) {
                        String pubA = a.optString("pub", "").trim();
                        String pubB = b.optString("pub", "").trim();
                        int cmpPub = pubA.compareToIgnoreCase(pubB);
                        if (cmpPub != 0) {
                            return cmpPub;
                        }
                        String pidA = a.optString("pid", a.optString("IdProdotto", ""));
                        String pidB = b.optString("pid", b.optString("IdProdotto", ""));
                        return pidA.compareToIgnoreCase(pidB);
                    }
                });
            }

            JSONArray sortedResult = new JSONArray();
            for (int i = 0; i < enrichedLines.size(); i++) {
                sortedResult.put(enrichedLines.get(i));
            }
            return sortedResult;
        } catch (JSONException e) {
            e.printStackTrace();
        }
        return result;
    }

    public int indexProdottoInArray(JSONObject prod, JSONArray array) {
        String prodId = prod.has("pid") ? prod.optString("pid", "") : prod.optString("IdProdotto", "");
        for (int i = 0; i < array.length(); i++) {
            try {
                JSONObject item = array.getJSONObject(i);
                String itemId = item.has("pid") ? item.optString("pid", "") : item.optString("IdProdotto", "");
                if (!itemId.isEmpty() && itemId.equals(prodId)) {
                    return i;
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        return -1;
    }

    public JSONObject getByIdOrdine(String idOrdine) {
        return getById(idOrdine);
    }

    /**
     * Verifica se almeno uno degli ordini selezionati ha già una o più righe con quantità prelevata > 0.
     */
    public boolean hasAnyScannedLine(ArrayList<String> idOrdini) {
        if (idOrdini == null || idOrdini.isEmpty()) {
            return false;
        }
        if (ordini == null) {
            load();
        }
        JSONArray ordiniSelezionati = getByNumero(idOrdini);
        for (int i = 0; i < ordiniSelezionati.length(); i++) {
            JSONObject ordObj = ordiniSelezionati.optJSONObject(i);
            if (ordObj == null) {
                continue;
            }
            JSONArray prd = ordObj.has("prodotti") ? ordObj.optJSONArray("prodotti") : ordObj.optJSONArray("prd");
            if (prd == null) {
                continue;
            }
            for (int j = 0; j < prd.length(); j++) {
                JSONObject riga = prd.optJSONObject(j);
                if (riga == null) {
                    continue;
                }
                String cleanScan = riga.optString("Scannerizzato", "0").replace(',', '.');
                float scan = Utils.isFloat(cleanScan) ? Utils.floatRound(Float.parseFloat(cleanScan), 3) : 0.0f;
                if (scan > 0.0f) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Aggiorna la quantità prelevata per un prodotto su più ordini raggruppati,
     * distribuendo la quantità totale scansionata in sequenza sulle righe degli ordini selezionati.
     */
    public boolean setProdottoScannerizzatoRaggruppato(ArrayList<String> idOrdini, String idRigaFallback, String scannerizzatoTotale, String forzaScan) {
        if (idOrdini == null || idOrdini.isEmpty()) {
            return false;
        }
        if (ordini == null) {
            load();
        }
        String targetPid = "";
        for (int i = 0; i < ordini.length(); i++) {
            JSONObject ordObj = ordini.optJSONObject(i);
            if (ordObj == null || !idOrdini.contains(ordObj.optString("ido", ""))) {
                continue;
            }
            JSONArray prd = ordObj.has("prodotti") ? ordObj.optJSONArray("prodotti") : ordObj.optJSONArray("prd");
            if (prd == null) {
                continue;
            }
            for (int j = 0; j < prd.length(); j++) {
                JSONObject riga = prd.optJSONObject(j);
                if (riga == null) {
                    continue;
                }
                String rId = riga.has("IdRigaOrdine") ? riga.optString("IdRigaOrdine", "") : riga.optString("IdRiga", "");
                if (rId.equals(idRigaFallback)) {
                    targetPid = riga.has("pid") ? riga.optString("pid", "") : riga.optString("IdProdotto", "");
                    break;
                }
            }
            if (!targetPid.isEmpty()) {
                break;
            }
        }
        if (targetPid.isEmpty()) {
            return aggiornaOrdine(idOrdini.get(0), idRigaFallback, scannerizzatoTotale, forzaScan);
        }

        String cleanScan = scannerizzatoTotale != null ? scannerizzatoTotale.replace(',', '.') : "0";
        float remainingToAssign = Utils.isFloat(cleanScan) ? Utils.floatRound(Float.parseFloat(cleanScan), 3) : 0.0f;
        boolean updated = false;

        // Ordina gli idOrdini per priorità decrescente così lo smistamento assegna prima ai più urgenti
        List<String> sortedIdOrdini = new ArrayList<>(idOrdini);
        Collections.sort(sortedIdOrdini, new Comparator<String>() {
            @Override
            public int compare(String idoA, String idoB) {
                JSONObject oA = getById(idoA);
                JSONObject oB = getById(idoB);
                return Integer.compare(Utils.getOrderPriorityValue(oB), Utils.getOrderPriorityValue(oA));
            }
        });

        for (int idx = 0; idx < sortedIdOrdini.size(); idx++) {
            String currentIdo = sortedIdOrdini.get(idx);
            for (int i = 0; i < ordini.length(); i++) {
                try {
                    JSONObject ordine = ordini.getJSONObject(i);
                    if (!ordine.optString("ido", "").equals(currentIdo)) {
                        continue;
                    }
                    JSONArray prd = ordine.has("prodotti") ? ordine.optJSONArray("prodotti") : ordine.optJSONArray("prd");
                    if (prd == null) {
                        prd = new JSONArray();
                    }
                    boolean orderModified = false;
                    for (int j = 0; j < prd.length(); j++) {
                        JSONObject riga = prd.getJSONObject(j);
                        String rigaPid = riga.has("pid") ? riga.optString("pid", "") : riga.optString("IdProdotto", "");
                        float qty = Float.parseFloat(riga.optString("Qty", "0").replace(',', '.'));
                        qty = Utils.floatRound(qty, 3);
                        if (rigaPid.equals(targetPid)) {
                            String prevRaw = riga.optString("Scannerizzato", "0").replace(',', '.');
                            float prevVal = Utils.isFloat(prevRaw) ? Utils.floatRound(Float.parseFloat(prevRaw), 3) : 0.0f;
                            float assigned = Math.min(qty, Math.max(0.0f, remainingToAssign));
                            assigned = Utils.floatRound(assigned, 3);
                            remainingToAssign = Utils.floatRound(Math.max(0.0f, remainingToAssign - assigned), 3);
                            float delta = Utils.floatRound(assigned - prevVal, 3);
                            if (delta > 0.0f && this.sharedPref != null) {
                                String rId = riga.has("IdRigaOrdine") ? riga.optString("IdRigaOrdine", "") : riga.optString("IdRiga", "");
                                this.sharedPref.recordPickDeltaToday(currentIdo, rId, delta);
                            }
                            riga.put("Scannerizzato", String.valueOf(assigned));
                            riga.put("updated", "1");
                            if (forzaScan != null && !forzaScan.isEmpty()) {
                                riga.put("forza_scan", forzaScan);
                            }
                            prd.put(j, riga);
                            orderModified = true;
                        }
                    }
                    if (orderModified) {
                        ordine.put("prodotti", prd);
                        ordine.put("updated", "1");
                        // In presa multipla l'ordine resta sempre in coda ("0") per il successivo packing
                        if (!"1".equals(ordine.optString("StatoOrdine", "0"))) {
                            ordine.put("StatoOrdine", "0");
                        }
                        ordini.put(i, ordine);
                        updated = true;
                    }
                } catch (JSONException e) {
                    e.printStackTrace();
                }
            }
        }
        if (updated) {
            try {
                UpdatesTracker.refreshOrdiniActivity();
                Utils.writeToFile(getPath(), ordini.toString());
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return updated;
    }

    public boolean setModalitaPrelievo(ArrayList<String> idOrdini, int modalita) {
        if (ordini == null) {
            load();
        }
        boolean updated = false;
        for (int i = 0; i < ordini.length(); i++) {
            try {
                JSONObject ordine = ordini.getJSONObject(i);
                if (idOrdini != null && idOrdini.contains(ordine.getString("ido"))) {
                    ordine.put("modalita_prelievo", modalita);
                    ordini.put(i, ordine);
                    updated = true;
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        if (updated) {
            try {
                Utils.writeToFile(getPath(), ordini.toString());
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return updated;
    }

    public boolean setProdottoScannerizzato(String idOrdine, String idRiga, String scannerizzato, String forzaScan) {
        return aggiornaOrdine(idOrdine, idRiga, scannerizzato, forzaScan);
    }

    public boolean completa(ArrayList<String> idOrdini, String numeroColli, String note) {
        if (idOrdini == null || idOrdini.isEmpty()) {
            return false;
        }
        boolean allOk = true;
        for (int i = 0; i < idOrdini.size(); i++) {
            if (!chiudiOrdine(idOrdini.get(i), numeroColli, note)) {
                allOk = false;
            }
        }
        return allOk;
    }

    public Ordine load() {
        synchronized (Ordine.class) {
            try {
                String content = Utils.readFromFile(getPath());
                if (content == null || content.trim().isEmpty()) {
                    ordini = new JSONArray();
                } else {
                    ordini = new JSONArray(content);
                }
            } catch (JSONException e) {
                e.printStackTrace();
                ordini = new JSONArray();
            }
            return this;
        }
    }

    public void reload() {
        synchronized (Ordine.class) {
            ordini = null;
            load();
        }
    }
}
