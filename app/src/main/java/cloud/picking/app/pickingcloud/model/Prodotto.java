package cloud.picking.app.pickingcloud.model;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;

import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.Utils;

public class Prodotto {
    private static final String FILE_NAME = "prodotti.json";
    private static final String TAG = "Prodotto";
    private static JSONArray prodotti = null;
    private static HashMap<String, JSONObject> indexByPid = null;
    private static HashMap<String, JSONObject> indexByEan = null;
    private static String loadedPath = null;
    private static long loadedLastModified = -1L;
    private SharedPref sharedPref;

    public Prodotto(Context context) {
        this(new SharedPref(context));
    }

    public Prodotto(SharedPref sharedPref) {
        this.sharedPref = sharedPref;
    }

    private static synchronized void rebuildIndexes() {
        int len = prodotti != null ? prodotti.length() : 0;
        indexByPid = new HashMap<>(Math.max(16, len));
        indexByEan = new HashMap<>(Math.max(16, len * 2));
        if (prodotti == null) {
            return;
        }
        for (int i = 0; i < len; i++) {
            JSONObject item = prodotti.optJSONObject(i);
            if (item == null) {
                continue;
            }
            String pid = Utils.sanitizeBarcode(item.optString("pid", ""));
            if (!pid.isEmpty()) {
                indexByPid.put(pid, item);
                indexByEan.put(pid.toLowerCase(), item);
            }
            String barCode = Utils.sanitizeBarcode(item.optString("BarCode", ""));
            if (!barCode.isEmpty()) {
                indexByEan.put(barCode.toLowerCase(), item);
            }
            JSONArray codes = item.optJSONArray("codes");
            if (codes != null) {
                for (int j = 0; j < codes.length(); j++) {
                    String code = Utils.sanitizeBarcode(codes.optString(j, ""));
                    if (!code.isEmpty()) {
                        indexByEan.put(code.toLowerCase(), item);
                    }
                }
            }
        }
    }

    public JSONObject getByIdProdotto(String pid) {
        if (pid == null) {
            return null;
        }
        load();
        String cleanPid = Utils.sanitizeBarcode(pid);
        if (cleanPid.isEmpty()) {
            return null;
        }
        return indexByPid != null ? indexByPid.get(cleanPid) : null;
    }

    public String getPath() {
        return this.sharedPref.getFolderDir() + FILE_NAME;
    }

    public JSONArray getProdotti() {
        load();
        return prodotti;
    }

    public JSONObject getProdottoByEAN(String ean) {
        if (ean == null) {
            return null;
        }
        String cleanEan = Utils.sanitizeBarcode(ean);
        if (cleanEan.isEmpty()) {
            return null;
        }
        load();
        return indexByEan != null ? indexByEan.get(cleanEan.toLowerCase()) : null;
    }

    public boolean isLoaded() {
        String path = getPath();
        return prodotti != null && indexByPid != null && indexByEan != null && path.equals(loadedPath);
    }

    public synchronized void load() {
        String path = getPath();
        File file = new File(path);
        long lastMod = file.exists() ? file.lastModified() : -1L;
        if (prodotti != null
                && indexByPid != null
                && indexByEan != null
                && path.equals(loadedPath)
                && lastMod == loadedLastModified) {
            return;
        }
        try {
            String content = Utils.readFromFile(path);
            if (content == null || content.trim().isEmpty()) {
                prodotti = new JSONArray();
            } else {
                prodotti = new JSONArray(content);
            }
        } catch (JSONException e) {
            e.printStackTrace();
            prodotti = new JSONArray();
        }
        loadedPath = path;
        loadedLastModified = lastMod;
        rebuildIndexes();
    }

    public synchronized void reload() {
        prodotti = null;
        indexByPid = null;
        indexByEan = null;
        loadedPath = null;
        loadedLastModified = -1L;
        load();
    }

    public void updateUbicazione(String pid, String ubi) {
        load();
        String cleanPid = Utils.sanitizeBarcode(pid);
        JSONObject indexed = indexByPid != null ? indexByPid.get(cleanPid) : null;
        if (indexed != null) {
            try {
                indexed.put("pub", ubi);
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }
        try {
            String path = getPath();
            Utils.writeToFile(path, prodotti.toString());
            File file = new File(path);
            loadedPath = path;
            loadedLastModified = file.exists() ? file.lastModified() : -1L;
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
