package cloud.picking.app.pickingcloud.helper;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.HurlStack;
import com.android.volley.toolbox.Volley;

import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;
import java.util.Enumeration;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

import cloud.picking.app.pickingcloud.R;

public class VolleyController {
    private static final String TAG = "VolleyController";
    private static Context mCtx;
    private static VolleyController mInstance;
    private RequestQueue mRequestQueue;

    private VolleyController(Context context) {
        mCtx = context;
        this.mRequestQueue = getRequestQueue();
    }

    public static synchronized VolleyController getInstance(Context context) {
        synchronized (VolleyController.class) {
            if (mInstance == null) {
                mInstance = new VolleyController(context);
            }
            return mInstance;
        }
    }

    public RequestQueue getRequestQueue() {
        if (this.mRequestQueue == null) {
            Context appCtx = mCtx.getApplicationContext();
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                SSLSocketFactory sslSocketFactory = createCompatSslSocketFactory(appCtx);
                if (sslSocketFactory != null) {
                    this.mRequestQueue = Volley.newRequestQueue(appCtx, new HurlStack(null, sslSocketFactory));
                } else {
                    this.mRequestQueue = Volley.newRequestQueue(appCtx);
                }
            } else {
                this.mRequestQueue = Volley.newRequestQueue(appCtx);
            }
        }
        return this.mRequestQueue;
    }

    /**
     * Fallback TLS per Android 5.x-6.x (API 21-23), dove network_security_config.xml
     * non è supportato: combina le CA di sistema con i certificati root ufficiali in @raw/picking_ca_bundle.
     */
    private static SSLSocketFactory createCompatSslSocketFactory(Context context) {
        InputStream in = null;
        try {
            KeyStore combined = KeyStore.getInstance(KeyStore.getDefaultType());
            combined.load(null, null);

            // Copia le CA di sistema Android
            try {
                KeyStore sysStore = KeyStore.getInstance("AndroidCAStore");
                sysStore.load(null, null);
                Enumeration<String> aliases = sysStore.aliases();
                while (aliases.hasMoreElements()) {
                    String alias = aliases.nextElement();
                    Certificate cert = sysStore.getCertificate(alias);
                    if (cert != null) {
                        combined.setCertificateEntry("sys_" + alias, cert);
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Impossibile caricare AndroidCAStore: " + e.getMessage());
            }

            // Aggiunge le CA root ufficiali (USERTrust RSA, Sectigo R46, ISRG Root X1)
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            in = context.getResources().openRawResource(R.raw.picking_ca_bundle);
            Collection<? extends Certificate> certs = cf.generateCertificates(in);
            int idx = 0;
            for (Certificate cert : certs) {
                combined.setCertificateEntry("picking_ca_" + (idx++), cert);
            }

            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(combined);

            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, tmf.getTrustManagers(), null);
            return sslContext.getSocketFactory();
        } catch (Exception e) {
            Log.e(TAG, "Errore creazione SSLSocketFactory compat: " + e.getMessage(), e);
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public <T> void addToRequestQueue(Request<T> req) {
        getRequestQueue().add(req);
    }
}
