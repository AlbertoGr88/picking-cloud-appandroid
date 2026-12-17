package cloud.picking.app.pickingcloud.helper;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.support.v4.content.FileProvider;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;

import cloud.picking.app.pickingcloud.BuildConfig;
import cloud.picking.app.pickingcloud.activity.SyncActivity;
import cloud.picking.app.pickingcloud.model.Lista;
import cloud.picking.app.pickingcloud.model.Ordine;
import cloud.picking.app.pickingcloud.model.UbicazioneTemporanea;

/**
 * Gestore aggiornamenti OTA direttamente dall'app.
 * Legge https://picking.cloud/apk/version.json, confronta versionCode con BuildConfig.VERSION_CODE,
 * scarica l'APK nella cache dell'app e avvia l'installer di sistema tramite FileProvider.
 */
public class AppUpdater {
    private static final String TAG = "AppUpdater";
    public static final String BASE_URL = "https://picking.cloud/apk/";
    public static final String VERSION_JSON_URL = BASE_URL + "version.json";
    private static final String UPDATES_DIR = "updates";
    private static final String APK_FILE_NAME = "pickingcloud-update.apk";
    private static final long AUTO_CHECK_INTERVAL_MS = 30L * 60L * 1000L; // 30 minuti
    private static final int MAX_REDIRECTS = 5;

    private static final AtomicBoolean checkInProgress = new AtomicBoolean(false);
    private static final AtomicBoolean downloadInProgress = new AtomicBoolean(false);
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static long lastAutoCheckMs = 0L;
    private static UpdateInfo pendingInstallAfterPermission = null;

    public static class UpdateInfo {
        public final int versionCode;
        public final String versionName;
        public final String apkUrl;
        public final String changelog;
        public final boolean mandatory;
        public final String sha256;

        public UpdateInfo(int versionCode, String versionName, String apkUrl, String changelog, boolean mandatory, String sha256) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.apkUrl = apkUrl;
            this.changelog = changelog;
            this.mandatory = mandatory;
            this.sha256 = sha256;
        }
    }

    /**
     * Rimuove eventuali APK di aggiornamento residui in cache per non occupare spazio sul palmare.
     */
    public static void cleanupOldApks(final Context context) {
        if (context == null) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    deleteUpdatesDir(appCtx.getExternalCacheDir());
                    deleteUpdatesDir(appCtx.getCacheDir());
                } catch (Exception ignored) {
                }
            }
        });
    }

    private static void deleteUpdatesDir(File cacheRoot) {
        if (cacheRoot == null) {
            return;
        }
        File dir = new File(cacheRoot, UPDATES_DIR);
        if (!dir.exists() || !dir.isDirectory()) {
            return;
        }
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f != null && f.isFile()) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        }
    }

    /**
     * Se l'utente è appena tornato dalle impostazioni Android dopo aver abilitato
     * "Consenti da questa origine" (Android 8+), riprende automaticamente il download/installazione.
     */
    public static void resumePendingInstallIfPermitted(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        UpdateInfo pending = pendingInstallAfterPermission;
        if (pending == null) {
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || activity.getPackageManager().canRequestPackageInstalls()) {
            pendingInstallAfterPermission = null;
            downloadAndInstall(activity, pending);
        }
    }

    /**
     * Controlla la disponibilità di una nuova versione su https://picking.cloud/apk/version.json.
     *
     * @param activity      Activity corrente per mostrare dialog/progresso
     * @param userInitiated true se avviato manualmente (mostra sempre esito), false se automatico all'avvio
     */
    public static void checkForUpdate(final Activity activity, final boolean userInitiated) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (!Utils.isConnected(activity)) {
            if (userInitiated) {
                Utils.showToast(activity, "Non sei connesso ad internet.");
            }
            return;
        }
        long now = System.currentTimeMillis();
        if (!userInitiated && (now - lastAutoCheckMs) < AUTO_CHECK_INTERVAL_MS) {
            return;
        }
        if (downloadInProgress.get()) {
            if (userInitiated) {
                Utils.showToast(activity, "Download aggiornamento già in corso");
            }
            return;
        }
        if (!checkInProgress.compareAndSet(false, true)) {
            if (userInitiated) {
                Utils.showToast(activity, "Verifica aggiornamenti già in corso...");
            }
            return;
        }
        if (!userInitiated) {
            lastAutoCheckMs = now;
        }

        final Context appCtx = activity.getApplicationContext();
        final ProgressDialog checkingDialog;
        if (userInitiated) {
            checkingDialog = new ProgressDialog(activity);
            checkingDialog.setMessage("Verifica aggiornamenti in corso...");
            checkingDialog.setIndeterminate(true);
            checkingDialog.setCancelable(false);
            checkingDialog.show();
        } else {
            checkingDialog = null;
        }

        AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String urlWithNoCache = VERSION_JSON_URL + "?t=" + System.currentTimeMillis();
                    String jsonStr = fetchTextWithRedirects(appCtx, urlWithNoCache, 10000, 15000);
                    JSONObject obj = new JSONObject(jsonStr);

                    int remoteCode = obj.optInt("versionCode", 0);
                    String remoteName = obj.optString("versionName", "").trim();
                    if (remoteName.isEmpty() && remoteCode > 0) {
                        remoteName = String.valueOf(remoteCode);
                    }
                    String rawApkUrl = obj.optString("apkUrl", "").trim();
                    if (!rawApkUrl.isEmpty() && !rawApkUrl.startsWith("http://") && !rawApkUrl.startsWith("https://")) {
                        rawApkUrl = BASE_URL + (rawApkUrl.startsWith("/") ? rawApkUrl.substring(1) : rawApkUrl);
                    }
                    String changelog = obj.optString("changelog", "").trim();
                    boolean mandatory = obj.optBoolean("mandatory", false);
                    String sha256 = obj.optString("sha256", "").trim();

                    if (remoteCode <= 0 || rawApkUrl.isEmpty()) {
                        throw new IllegalStateException("File version.json non valido");
                    }

                    final UpdateInfo info = new UpdateInfo(remoteCode, remoteName, rawApkUrl, changelog, mandatory, sha256);
                    final boolean hasUpdate = info.versionCode > BuildConfig.VERSION_CODE;
                    final int unsyncedCount = hasUpdate ? countUnsyncedItems(appCtx) : 0;

                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            dismissSafe(checkingDialog);
                            checkInProgress.set(false);
                            if (activity.isFinishing() || activity.isDestroyed()) {
                                return;
                            }
                            if (hasUpdate) {
                                showUpdateDialog(activity, info, unsyncedCount);
                            } else if (userInitiated) {
                                Utils.showToast(activity, "L'app è già aggiornata (v" + BuildConfig.VERSION_NAME + ")");
                            }
                        }
                    });
                } catch (final Exception e) {
                    Log.e(TAG, "Errore verifica aggiornamenti: " + e.getMessage(), e);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            dismissSafe(checkingDialog);
                            checkInProgress.set(false);
                            if (!userInitiated || activity.isFinishing() || activity.isDestroyed()) {
                                return;
                            }
                            Utils.toast(activity, "Impossibile verificare gli aggiornamenti. Riprova più tardi.", 1);
                        }
                    });
                }
            }
        });
    }

    private static int countUnsyncedItems(Context appCtx) {
        int total = 0;
        try {
            SharedPref sp = new SharedPref(appCtx);
            if (!sp.isAuth()) {
                return 0;
            }
            Ordine ordine = new Ordine(sp).load();
            total += ordine.getDaSincronizzare().length();

            Lista lista = new Lista(sp);
            lista.load();
            total += lista.getCompletedCount();

            UbicazioneTemporanea ubi = new UbicazioneTemporanea(sp).load();
            total += ubi.get().length();
        } catch (Exception ignored) {
        }
        return total;
    }

    private static void showUpdateDialog(final Activity activity, final UpdateInfo info, int unsyncedCount) {
        StringBuilder msg = new StringBuilder();
        msg.append("Versione installata: ").append(BuildConfig.VERSION_NAME)
                .append(" (build ").append(BuildConfig.VERSION_CODE).append(")\n");
        msg.append("Nuova versione: ").append(info.versionName)
                .append(" (build ").append(info.versionCode).append(")");
        if (!info.changelog.isEmpty()) {
            msg.append("\n\nNovità:\n").append(info.changelog);
        }
        if (unsyncedCount > 0) {
            msg.append("\n\nAttenzione: hai ")
                    .append(unsyncedCount)
                    .append(unsyncedCount == 1 ? " elemento non sincronizzato" : " elementi non sincronizzati")
                    .append(" sul terminale. Ti consigliamo di sincronizzare prima di aggiornare.");
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle("Aggiornamento disponibile (v" + info.versionName + ")")
                .setMessage(msg.toString())
                .setCancelable(!info.mandatory)
                .setPositiveButton("Aggiorna ora", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startDownloadWithPermissionCheck(activity, info);
                    }
                });

        if (unsyncedCount > 0) {
            builder.setNeutralButton("Sincronizza prima", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    activity.startActivity(new Intent(activity, SyncActivity.class));
                }
            });
        }

        if (!info.mandatory) {
            builder.setNegativeButton("Più tardi", null);
        }

        builder.create().show();
    }

    private static void startDownloadWithPermissionCheck(final Activity activity, final UpdateInfo info) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            pendingInstallAfterPermission = info;
            new AlertDialog.Builder(activity)
                    .setTitle("Autorizzazione richiesta")
                    .setMessage("Per installare gli aggiornamenti direttamente dall'app, attiva l'opzione \"Consenti da questa origine\" per Picking Cloud nelle impostazioni e poi torna indietro.")
                    .setCancelable(!info.mandatory)
                    .setPositiveButton("Apri impostazioni", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            try {
                                Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                                intent.setData(Uri.parse("package:" + activity.getPackageName()));
                                activity.startActivity(intent);
                            } catch (Exception e) {
                                Log.e(TAG, "Impossibile aprire impostazioni sorgenti sconosciute: " + e.getMessage());
                                pendingInstallAfterPermission = null;
                                Utils.toast(activity, "Abilita 'Origini sconosciute' nelle impostazioni Android", 1);
                            }
                        }
                    })
                    .setNegativeButton(info.mandatory ? null : "Annulla", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            pendingInstallAfterPermission = null;
                        }
                    })
                    .create()
                    .show();
            return;
        }
        downloadAndInstall(activity, info);
    }

    private static void downloadAndInstall(final Activity activity, final UpdateInfo info) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (!downloadInProgress.compareAndSet(false, true)) {
            Utils.showToast(activity, "Download aggiornamento già in corso");
            return;
        }

        final Context appCtx = activity.getApplicationContext();
        final AtomicBoolean cancelled = new AtomicBoolean(false);

        final ProgressDialog progressDialog = new ProgressDialog(activity);
        progressDialog.setTitle("Download aggiornamento v" + info.versionName);
        progressDialog.setMessage("Download in corso...");
        progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progressDialog.setIndeterminate(true);
        progressDialog.setMax(100);
        progressDialog.setCancelable(false);
        if (!info.mandatory) {
            progressDialog.setButton(DialogInterface.BUTTON_NEGATIVE, "Annulla", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    cancelled.set(true);
                }
            });
        }
        progressDialog.show();

        AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                File tmpFile = null;
                HttpURLConnection conn = null;
                InputStream in = null;
                FileOutputStream out = null;
                try {
                    File cacheRoot = appCtx.getExternalCacheDir();
                    if (cacheRoot == null || (!cacheRoot.exists() && !cacheRoot.mkdirs())) {
                        cacheRoot = appCtx.getCacheDir();
                    }
                    File updatesDir = new File(cacheRoot, UPDATES_DIR);
                    if (!updatesDir.exists() && !updatesDir.mkdirs()) {
                        throw new IllegalStateException("Impossibile creare cartella cache aggiornamenti");
                    }

                    File targetFile = new File(updatesDir, APK_FILE_NAME);
                    if (targetFile.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        targetFile.delete();
                    }
                    tmpFile = new File(updatesDir, APK_FILE_NAME + ".tmp");
                    if (tmpFile.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        tmpFile.delete();
                    }

                    conn = openConnectionWithRedirects(appCtx, info.apkUrl, 15000, 30000);
                    int status = conn.getResponseCode();
                    if (status < 200 || status >= 300) {
                        throw new IllegalStateException("Errore HTTP " + status + " durante il download dell'APK");
                    }

                    final long totalBytes = conn.getContentLength();
                    in = new BufferedInputStream(conn.getInputStream());
                    out = new FileOutputStream(tmpFile);

                    byte[] buffer = new byte[16384];
                    long downloaded = 0;
                    int bytesRead;
                    int lastPercent = -1;
                    long lastUiUpdateMs = 0;

                    while ((bytesRead = in.read(buffer)) != -1) {
                        if (cancelled.get()) {
                            throw new InterruptedException("Download annullato dall'utente");
                        }
                        out.write(buffer, 0, bytesRead);
                        downloaded += bytesRead;

                        long now = System.currentTimeMillis();
                        if (totalBytes > 0) {
                            final int percent = (int) Math.min(100, (downloaded * 100L) / totalBytes);
                            if (percent != lastPercent && (now - lastUiUpdateMs >= 120 || percent == 100)) {
                                lastPercent = percent;
                                lastUiUpdateMs = now;
                                final String sizeInfo = formatMb(downloaded) + " / " + formatMb(totalBytes);
                                mainHandler.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (progressDialog.isShowing()) {
                                            progressDialog.setIndeterminate(false);
                                            progressDialog.setProgress(percent);
                                            progressDialog.setMessage("Scaricati " + sizeInfo);
                                        }
                                    }
                                });
                            }
                        } else if (now - lastUiUpdateMs >= 250) {
                            lastUiUpdateMs = now;
                            final String sizeInfo = formatMb(downloaded);
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (progressDialog.isShowing()) {
                                        progressDialog.setMessage("Scaricati " + sizeInfo + "...");
                                    }
                                }
                            });
                        }
                    }

                    out.flush();
                    out.close();
                    out = null;
                    in.close();
                    in = null;

                    if (downloaded <= 0 || !tmpFile.exists() || tmpFile.length() <= 0) {
                        throw new IllegalStateException("File APK scaricato vuoto o danneggiato");
                    }

                    if (!info.sha256.isEmpty()) {
                        String actualSha = computeSha256(tmpFile);
                        if (!info.sha256.equalsIgnoreCase(actualSha)) {
                            throw new SecurityException("Verifica integrità APK fallita (SHA-256 non valido)");
                        }
                    }

                    if (!tmpFile.renameTo(targetFile)) {
                        throw new IllegalStateException("Impossibile finalizzare il file APK");
                    }

                    final File apkToInstall = targetFile;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            dismissSafe(progressDialog);
                            downloadInProgress.set(false);
                            if (!activity.isFinishing() && !activity.isDestroyed()) {
                                launchApkInstaller(activity, apkToInstall);
                            }
                        }
                    });
                } catch (final InterruptedException cancelledEx) {
                    deleteQuietly(tmpFile);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            dismissSafe(progressDialog);
                            downloadInProgress.set(false);
                            if (!activity.isFinishing() && !activity.isDestroyed()) {
                                Utils.showToast(activity, "Download aggiornamento annullato");
                            }
                        }
                    });
                } catch (final Exception e) {
                    Log.e(TAG, "Errore download aggiornamento: " + e.getMessage(), e);
                    deleteQuietly(tmpFile);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            dismissSafe(progressDialog);
                            downloadInProgress.set(false);
                            if (!activity.isFinishing() && !activity.isDestroyed()) {
                                Utils.toast(activity, "Errore durante il download dell'aggiornamento: " + e.getMessage(), 1);
                            }
                        }
                    });
                } finally {
                    try {
                        if (out != null) {
                            out.close();
                        }
                    } catch (Exception ignored) {
                    }
                    try {
                        if (in != null) {
                            in.close();
                        }
                    } catch (Exception ignored) {
                    }
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }
        });
    }

    private static void launchApkInstaller(Activity activity, File apkFile) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            Uri apkUri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                apkUri = FileProvider.getUriForFile(activity, BuildConfig.APPLICATION_ID + ".fileprovider", apkFile);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                apkUri = Uri.fromFile(apkFile);
            }
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Errore avvio installer APK: " + e.getMessage(), e);
            Utils.toast(activity, "Impossibile avviare l'installazione: " + e.getMessage(), 1);
        }
    }

    private static HttpURLConnection openConnectionWithRedirects(Context appCtx, String initialUrl, int connectTimeoutMs, int readTimeoutMs) throws Exception {
        String currentUrl = initialUrl;
        SSLSocketFactory compatSslFactory = Build.VERSION.SDK_INT < Build.VERSION_CODES.N
                ? VolleyController.createCompatSslSocketFactory(appCtx)
                : null;

        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            URL url = new URL(currentUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            if (conn instanceof HttpsURLConnection && compatSslFactory != null) {
                ((HttpsURLConnection) conn).setSSLSocketFactory(compatSslFactory);
            }
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestProperty("Cache-Control", "no-cache");
            conn.setRequestProperty("Connection", "close");
            conn.connect();

            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307
                    || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.trim().isEmpty()) {
                    throw new IllegalStateException("Redirect senza header Location (HTTP " + code + ")");
                }
                URL nextUrl = new URL(url, location.trim());
                currentUrl = nextUrl.toString();
                continue;
            }
            return conn;
        }
        throw new IllegalStateException("Troppi redirect durante la connessione");
    }

    private static String fetchTextWithRedirects(Context appCtx, String urlStr, int connectTimeoutMs, int readTimeoutMs) throws Exception {
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            conn = openConnectionWithRedirects(appCtx, urlStr, connectTimeoutMs, readTimeoutMs);
            int status = conn.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("HTTP " + status);
            }
            in = new BufferedInputStream(conn.getInputStream());
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                baos.write(buf, 0, n);
            }
            return baos.toString("UTF-8");
        } finally {
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Exception ignored) {
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String computeSha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(file);
            byte[] buf = new byte[16384];
            int n;
            while ((n = fis.read(buf)) != -1) {
                digest.update(buf, 0, n);
            }
        } finally {
            if (fis != null) {
                try {
                    fis.close();
                } catch (Exception ignored) {
                }
            }
        }
        byte[] hash = digest.digest();
        StringBuilder sb = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            sb.append(String.format(Locale.US, "%02x", b & 0xff));
        }
        return sb.toString();
    }

    private static String formatMb(long bytes) {
        double mb = bytes / (1024.0 * 1024.0);
        return String.format(Locale.ITALY, "%.1f MB", mb);
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static void dismissSafe(ProgressDialog dialog) {
        if (dialog != null && dialog.isShowing()) {
            try {
                dialog.dismiss();
            } catch (Exception ignored) {
            }
        }
    }
}
