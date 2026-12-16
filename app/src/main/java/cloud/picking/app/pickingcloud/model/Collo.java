package cloud.picking.app.pickingcloud.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Iterator;
import java.util.Set;

import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.Utils;

public class Collo {
    private static final String FILE_NAME = "colli.json";
    private static final String TAG = "Collo";
    private static JSONObject colli = null;
    private SharedPref sharedPref;

    public Collo(SharedPref sharedPref) {
        this.sharedPref = sharedPref;
    }

    public boolean clear() {
        synchronized (Collo.class) {
            colli = new JSONObject();
            try {
                return Utils.createOrWriteFile(getPath(), colli.toString());
            } catch (IOException e) {
                e.printStackTrace();
                return false;
            }
        }
    }

    public JSONObject get() {
        synchronized (Collo.class) {
            if (colli == null) {
                load();
            }
            return colli;
        }
    }

    public String getPath() {
        return this.sharedPref.getFolderDir() + FILE_NAME;
    }

    public Collo load() {
        synchronized (Collo.class) {
            try {
                String content = Utils.readFromFile(getPath());
                if (content == null || content.trim().isEmpty()) {
                    colli = new JSONObject();
                } else {
                    colli = new JSONObject(content);
                }
            } catch (JSONException e) {
                e.printStackTrace();
                colli = new JSONObject();
            }
            return this;
        }
    }

    public boolean applyServerDownloadSafely(JSONObject serverColli, Set<String> preserveOrderIds) {
        synchronized (Collo.class) {
            if (colli == null) {
                load();
            }
            JSONObject merged = new JSONObject();
            if (serverColli != null) {
                Iterator<String> keys = serverColli.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    try {
                        merged.put(key, serverColli.get(key));
                    } catch (JSONException e) {
                        e.printStackTrace();
                    }
                }
            }
            if (preserveOrderIds != null && !preserveOrderIds.isEmpty() && colli != null) {
                for (String ido : preserveOrderIds) {
                    if (ido != null && colli.has(ido)) {
                        try {
                            merged.put(ido, colli.get(ido));
                        } catch (JSONException e) {
                            e.printStackTrace();
                        }
                    }
                }
            }
            colli = merged;
            try {
                boolean written = Utils.createOrWriteFile(getPath(), colli.toString());
                if (written && (preserveOrderIds == null || preserveOrderIds.isEmpty())) {
                    this.sharedPref.setColliUpdated(false);
                }
                return written;
            } catch (IOException e) {
                e.printStackTrace();
                return false;
            }
        }
    }

    public boolean setColliOrdine(String idOrdine, JSONArray colliArray) {
        return save(idOrdine, colliArray);
    }

    public boolean save(String idOrdine, JSONArray colliArray) {
        synchronized (Collo.class) {
            if (colli == null) {
                load();
            }
            try {
                colli.put(idOrdine, colliArray);
                boolean written = Utils.createOrWriteFile(getPath(), colli.toString());
                if (written) {
                    this.sharedPref.setColliUpdated(true);
                }
                return written;
            } catch (JSONException e) {
                e.printStackTrace();
                return false;
            } catch (IOException e) {
                e.printStackTrace();
                return false;
            }
        }
    }
}
