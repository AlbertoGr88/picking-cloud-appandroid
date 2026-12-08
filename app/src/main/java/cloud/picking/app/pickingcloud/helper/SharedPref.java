package cloud.picking.app.pickingcloud.helper;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class SharedPref {
    public static final String AUTH = "auth";
    public static final String AUTOSYNC = "autosync";
    public static final String AUTO_ADD_QTY = "autoaddqty";
    public static final String AUTO_NEXT = "autonext";
    public static final String CODICE_LICENZA = "codice_licenza";
    public static final String COLLI_UPDATED = "colli_updated";
    // TODO: [TEST V2] Rimuovere CUSTOM_API_URL e relativi getter/setter al termine dei test v2
    public static final String CUSTOM_API_URL = "custom_api_url";
    public static final String DATABASE_NAME = "picking_prefs";
    public static final String FOLDER_DIR = "folder_dir";
    public static final String ID = "id";
    public static final String LICENSE = "license";
    public static final String MAX_PESO_COLLO_WARNING = "max_peso_collo_warning";
    public static final String MODULO_COLLI = "modulo_colli";
    public static final String PREFS_NAME = "picking_prefs";
    public static final String SESSION_NAME = "picking_cloud_web_api";
    public static final String SOFT_KEYBOARD = "keyboard";
    public static final String SOUND_ON_ERROR = "sound_on_error";
    public static final String UNSAVED_QTY_ACTION = "unsaved_qty_action";
    public static final String UNSAVED_QTY_ASK = "ask";
    public static final String UNSAVED_QTY_SAVE = "save";
    public static final String UNSAVED_QTY_DISCARD = "discard";
    public static final String DAILY_STATS_DATE = "daily_stats_date";
    public static final String DAILY_LOCAL_ORDER_IDS = "daily_local_order_ids";
    public static final String DAILY_LOCAL_ROW_KEYS = "daily_local_row_keys";
    public static final String DAILY_LOCAL_PIECES = "daily_local_pieces";
    public static final String DAILY_UNSYNCED_ORDER_IDS = "daily_unsynced_order_ids";
    public static final String DAILY_UNSYNCED_ROW_KEYS = "daily_unsynced_row_keys";
    public static final String DAILY_UNSYNCED_PIECES = "daily_unsynced_pieces";
    public static final String DAILY_SERVER_DATE = "daily_server_date";
    public static final String DAILY_SERVER_ORDERS = "daily_server_orders";
    public static final String DAILY_SERVER_ROWS = "daily_server_rows";
    public static final String DAILY_SERVER_PIECES = "daily_server_pieces";
    public static final String isFirstSyncPerformed = "isFirstSyncPerformed";

    private SharedPreferences authSharedPreferences = null;
    private Context c;
    private SharedPreferences.Editor editor = null;
    private SharedPreferences sharedPreferences;

    public SharedPref(Context context) {
        this.c = context;
        this.sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        Api.setCustomBaseUrl(getCustomApiUrl());
        if (isAuth()) {
            applyLicenseRouting();
        }
    }

    public String getCustomApiUrl() {
        return this.sharedPreferences.getString(CUSTOM_API_URL, null);
    }

    public void setCustomApiUrl(String customUrl) {
        String normalized = Api.normalizeCustomUrl(customUrl);
        if (normalized == null) {
            edit().remove(CUSTOM_API_URL).commit();
            Api.setCustomBaseUrl(null);
        } else {
            edit().putString(CUSTOM_API_URL, normalized).commit();
            Api.setCustomBaseUrl(normalized);
        }
    }

    public void applyLicenseRouting() {
        Api.setCustomBaseUrl(getCustomApiUrl());
        JSONObject auth = getAuth();
        if (auth != null) {
            Api.configureForLicense(auth.optString(CODICE_LICENZA, ""));
        } else {
            Api.configureForLicense(null);
        }
    }

    public SharedPreferences.Editor edit() {
        if (this.editor == null) {
            this.editor = this.sharedPreferences.edit();
        }
        return this.editor;
    }

    public JSONObject getAuth() {
        try {
            String raw = this.sharedPreferences.getString(AUTH, null);
            if (raw != null) {
                return new JSONObject(raw);
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        return null;
    }

    public SharedPreferences getAuthPrefs() {
        if (this.authSharedPreferences == null) {
            String fileName = getAuthPrefsFileName();
            if (fileName == null) {
                fileName = PREFS_NAME;
            }
            this.authSharedPreferences = this.c.getSharedPreferences(fileName, Context.MODE_PRIVATE);
        }
        return this.authSharedPreferences;
    }

    public SharedPreferences getAuthSharedPreferences() {
        return getAuthPrefs();
    }

    public String getAuthPrefsFileName() {
        try {
            JSONObject auth = getAuth();
            if (auth != null) {
                return auth.getString(CODICE_LICENZA) + "_" + auth.getString(ID) + "_" + PREFS_NAME;
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        return null;
    }

    public String getAuthSharedPreferencesName() {
        return getAuthPrefsFileName();
    }

    public String getDatabaseName() {
        return getAuthPrefsFileName();
    }

    public String getFolderDir() {
        String dir = this.sharedPreferences.getString(FOLDER_DIR, "");
        if (dir != null && !dir.isEmpty() && !dir.endsWith(java.io.File.separator)) {
            dir = dir + java.io.File.separator;
        }
        return dir;
    }

    public JSONObject getLicense() {
        try {
            String raw = this.sharedPreferences.getString(LICENSE, null);
            if (raw != null) {
                return new JSONObject(raw);
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
        return null;
    }

    public boolean isModuloColliEnabled() {
        JSONObject license = getLicense();
        if (license == null || !license.has(MODULO_COLLI)) {
            return false;
        }
        Object value = license.opt(MODULO_COLLI);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        if (value instanceof String) {
            String str = ((String) value).trim();
            return "1".equals(str) || "true".equalsIgnoreCase(str);
        }
        return false;
    }

    public String getSession() {
        return this.sharedPreferences.getString(SESSION_NAME, "");
    }

    public float getMaxPesoColloWarning() {
        String raw = getAuthPrefs().getString(MAX_PESO_COLLO_WARNING, "30");
        if (raw == null) {
            return 0.0f;
        }
        String clean = raw.trim().replace(',', '.');
        if (clean.isEmpty() || !Utils.isFloat(clean)) {
            return 0.0f;
        }
        float val = Utils.floatRound(Float.parseFloat(clean), 3);
        return val > 0.0f ? val : 0.0f;
    }

    public boolean isAuth() {
        return getAuth() != null;
    }

    public boolean isAutoAddQtyEnabled() {
        return getAuthPrefs().getBoolean(AUTO_ADD_QTY, false);
    }

    public boolean isAutoAddQty() {
        return isAutoAddQtyEnabled();
    }

    public boolean isAutoNextEnabled() {
        return getAuthPrefs().getBoolean(AUTO_NEXT, false);
    }

    public boolean isAutoNext() {
        return isAutoNextEnabled();
    }

    public boolean isAutoSyncEnabled() {
        return getAuthPrefs().getBoolean(AUTOSYNC, false);
    }

    public boolean isAutoSync() {
        return isAutoSyncEnabled();
    }

    public void isFirstSyncPerformed(boolean value) {
        getAuthPrefs().edit().putBoolean(isFirstSyncPerformed, value).commit();
    }

    public boolean isFirstSyncPerformed() {
        return getAuthPrefs().getBoolean(isFirstSyncPerformed, false);
    }

    public boolean isKeyboardVisible() {
        return getAuthPrefs().getBoolean(SOFT_KEYBOARD, false);
    }

    public boolean isSoundOnErrorEnabled() {
        return getAuthPrefs().getBoolean(SOUND_ON_ERROR, false);
    }

    public boolean isSoundOnError() {
        return isSoundOnErrorEnabled();
    }

    public String getUnsavedQtyAction() {
        String value = getAuthPrefs().getString(UNSAVED_QTY_ACTION, UNSAVED_QTY_ASK);
        if (UNSAVED_QTY_SAVE.equals(value) || UNSAVED_QTY_DISCARD.equals(value)) {
            return value;
        }
        return UNSAVED_QTY_ASK;
    }

    private String getTodayDateKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ITALY).format(new Date());
    }

    private Set<String> readStringSetPref(String key) {
        String raw = getAuthPrefs().getString(key, "");
        Set<String> result = new HashSet<>();
        if (raw != null && !raw.isEmpty()) {
            String[] parts = raw.split(",");
            for (String part : parts) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    result.add(trimmed);
                }
            }
        }
        return result;
    }

    private String serializeStringSet(Set<String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            if (v == null || v.trim().isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(v.trim());
        }
        return sb.toString();
    }

    private void ensureDailyStatsDate() {
        String today = getTodayDateKey();
        SharedPreferences prefs = getAuthPrefs();
        String savedDate = prefs.getString(DAILY_STATS_DATE, "");
        if (!today.equals(savedDate)) {
            prefs.edit()
                    .putString(DAILY_STATS_DATE, today)
                    .putString(DAILY_LOCAL_ORDER_IDS, "")
                    .putString(DAILY_LOCAL_ROW_KEYS, "")
                    .putFloat(DAILY_LOCAL_PIECES, 0.0f)
                    .putString(DAILY_UNSYNCED_ORDER_IDS, "")
                    .putString(DAILY_UNSYNCED_ROW_KEYS, "")
                    .putFloat(DAILY_UNSYNCED_PIECES, 0.0f)
                    .commit();
        }
    }

    public void recordOrderCompletedToday(String ido) {
        if (ido == null || ido.trim().isEmpty()) {
            return;
        }
        ensureDailyStatsDate();
        String cleanIdo = ido.trim();
        Set<String> localIds = readStringSetPref(DAILY_LOCAL_ORDER_IDS);
        Set<String> unsyncedIds = readStringSetPref(DAILY_UNSYNCED_ORDER_IDS);
        boolean changed = localIds.add(cleanIdo);
        changed = unsyncedIds.add(cleanIdo) || changed;
        if (changed) {
            getAuthPrefs().edit()
                    .putString(DAILY_LOCAL_ORDER_IDS, serializeStringSet(localIds))
                    .putString(DAILY_UNSYNCED_ORDER_IDS, serializeStringSet(unsyncedIds))
                    .commit();
        }
    }

    public void recordPickDeltaToday(String ido, String rigaId, float deltaPieces) {
        if (deltaPieces <= 0.0f) {
            return;
        }
        ensureDailyStatsDate();
        SharedPreferences prefs = getAuthPrefs();
        String rowKey = (ido != null ? ido.trim() : "") + ":" + (rigaId != null ? rigaId.trim() : "");
        Set<String> localRows = readStringSetPref(DAILY_LOCAL_ROW_KEYS);
        Set<String> unsyncedRows = readStringSetPref(DAILY_UNSYNCED_ROW_KEYS);
        if (!":".equals(rowKey)) {
            localRows.add(rowKey);
            unsyncedRows.add(rowKey);
        }
        float localPieces = Utils.floatRound(prefs.getFloat(DAILY_LOCAL_PIECES, 0.0f) + deltaPieces, 3);
        float unsyncedPieces = Utils.floatRound(prefs.getFloat(DAILY_UNSYNCED_PIECES, 0.0f) + deltaPieces, 3);
        prefs.edit()
                .putString(DAILY_LOCAL_ROW_KEYS, serializeStringSet(localRows))
                .putString(DAILY_UNSYNCED_ROW_KEYS, serializeStringSet(unsyncedRows))
                .putFloat(DAILY_LOCAL_PIECES, localPieces)
                .putFloat(DAILY_UNSYNCED_PIECES, unsyncedPieces)
                .commit();
    }

    /**
     * Recepimento opzionale delle statistiche giornaliere fornite dal backend in risposta a sync/download.
     * Formato atteso: {"ordini_evasi": 18, "righe_evase": 94, "pezzi_evasi": 312}
     */
    public void applyServerDailyStats(JSONObject statsOggi) {
        if (statsOggi == null) {
            return;
        }
        ensureDailyStatsDate();
        String today = getTodayDateKey();
        int orders = statsOggi.optInt("ordini_evasi", -1);
        int rows = statsOggi.optInt("righe_evase", -1);
        float pieces = statsOggi.has("pezzi_evasi")
                ? Utils.floatRound((float) statsOggi.optDouble("pezzi_evasi", -1.0d), 3)
                : -1.0f;
        SharedPreferences.Editor ed = getAuthPrefs().edit();
        ed.putString(DAILY_SERVER_DATE, today);
        if (orders >= 0) {
            ed.putInt(DAILY_SERVER_ORDERS, orders);
            ed.putString(DAILY_UNSYNCED_ORDER_IDS, "");
        }
        if (rows >= 0) {
            ed.putInt(DAILY_SERVER_ROWS, rows);
            ed.putString(DAILY_UNSYNCED_ROW_KEYS, "");
        }
        if (pieces >= 0.0f) {
            ed.putFloat(DAILY_SERVER_PIECES, pieces);
            ed.putFloat(DAILY_UNSYNCED_PIECES, 0.0f);
        }
        ed.commit();
    }

    public int getDailyOrdersCompletedCount() {
        ensureDailyStatsDate();
        SharedPreferences prefs = getAuthPrefs();
        String today = getTodayDateKey();
        if (today.equals(prefs.getString(DAILY_SERVER_DATE, ""))) {
            int serverOrders = prefs.getInt(DAILY_SERVER_ORDERS, -1);
            if (serverOrders >= 0) {
                return serverOrders + readStringSetPref(DAILY_UNSYNCED_ORDER_IDS).size();
            }
        }
        return readStringSetPref(DAILY_LOCAL_ORDER_IDS).size();
    }

    public int getDailyRowsPickedCount() {
        ensureDailyStatsDate();
        SharedPreferences prefs = getAuthPrefs();
        String today = getTodayDateKey();
        if (today.equals(prefs.getString(DAILY_SERVER_DATE, ""))) {
            int serverRows = prefs.getInt(DAILY_SERVER_ROWS, -1);
            if (serverRows >= 0) {
                return serverRows + readStringSetPref(DAILY_UNSYNCED_ROW_KEYS).size();
            }
        }
        return readStringSetPref(DAILY_LOCAL_ROW_KEYS).size();
    }

    public float getDailyPiecesPickedCount() {
        ensureDailyStatsDate();
        SharedPreferences prefs = getAuthPrefs();
        String today = getTodayDateKey();
        if (today.equals(prefs.getString(DAILY_SERVER_DATE, ""))) {
            float serverPieces = prefs.getFloat(DAILY_SERVER_PIECES, -1.0f);
            if (serverPieces >= 0.0f) {
                return Utils.floatRound(serverPieces + prefs.getFloat(DAILY_UNSYNCED_PIECES, 0.0f), 3);
            }
        }
        return Utils.floatRound(prefs.getFloat(DAILY_LOCAL_PIECES, 0.0f), 3);
    }

    public boolean hasColliUpdated() {
        return getAuthPrefs().getBoolean(COLLI_UPDATED, false);
    }

    public void setColliUpdated(boolean updated) {
        getAuthPrefs().edit().putBoolean(COLLI_UPDATED, updated).commit();
    }

    public void keyboard(boolean visible) {
        getAuthPrefs().edit().putBoolean(SOFT_KEYBOARD, visible).commit();
    }

    public String lastSync() {
        return getAuthPrefs().getString("last_sync", "-");
    }

    public void lastSync(String time) {
        getAuthPrefs().edit().putString("last_sync", time).commit();
    }

    public void logout() {
        edit().remove(AUTH).remove(LICENSE).commit();
        Api.configureForLicense(null);
    }

    public void saveSession(String session) {
        edit().putString(SESSION_NAME, session).commit();
    }

    public void setSession(String session) {
        saveSession(session);
    }

    public void setAuth(JSONObject auth) {
        if (auth != null) {
            edit().putString(AUTH, auth.toString()).commit();
            Api.configureForLicense(auth.optString(CODICE_LICENZA, ""));
        }
    }

    public void setFolderDir(String dir) {
        if (dir != null && !dir.isEmpty() && !dir.endsWith(java.io.File.separator)) {
            dir = dir + java.io.File.separator;
        }
        edit().putString(FOLDER_DIR, dir).commit();
    }

    public void setLicense(JSONObject license) {
        if (license != null) {
            edit().putString(LICENSE, license.toString()).commit();
        }
    }
}
