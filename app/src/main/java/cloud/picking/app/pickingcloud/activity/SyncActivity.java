package cloud.picking.app.pickingcloud.activity;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.support.design.widget.Snackbar;
import android.support.v7.app.AppCompatActivity;
import android.support.v7.widget.Toolbar;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.TextView;

import org.json.JSONObject;

import cloud.picking.app.pickingcloud.R;
import cloud.picking.app.pickingcloud.helper.SharedPref;
import cloud.picking.app.pickingcloud.helper.SyncManager;
import cloud.picking.app.pickingcloud.helper.Utils;

public class SyncActivity extends AppCompatActivity {
    private static final String TAG = "Sync";
    private Context c;
    private Snackbar errorSnackbar = null;
    private ProgressBar progress;
    private SharedPref sharedPref;
    private Snackbar successSnackbar = null;
    private boolean syncCompleta = false;
    private Button sync_button;
    private RelativeLayout sync_layout;
    private Button sync_orders_button;
    private TextView sync_time;

    private boolean isSyncCompleta() {
        return this.syncCompleta;
    }

    private void setSyncCompleta() {
        this.syncCompleta = true;
    }

    private void setSyncOrdini() {
        this.syncCompleta = false;
    }

    private void showError() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        this.errorSnackbar = Snackbar.make(findViewById(R.id.syncCoordinatorLayout), R.string.errore_riprova, Snackbar.LENGTH_LONG);
        this.errorSnackbar.getView().setBackgroundColor(getResources().getColor(android.R.color.holo_red_light));
        this.errorSnackbar.show();
    }

    private void showErrorDownload() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        this.errorSnackbar = Snackbar.make(findViewById(R.id.syncCoordinatorLayout), R.string.errore_download_riprova, Snackbar.LENGTH_LONG);
        this.errorSnackbar.getView().setBackgroundColor(getResources().getColor(android.R.color.holo_red_light));
        this.errorSnackbar.show();
    }

    private void showProgress(boolean show) {
        if (show) {
            if (this.progress != null) {
                this.progress.setVisibility(View.VISIBLE);
            }
            if (this.sync_layout != null) {
                this.sync_layout.setVisibility(View.GONE);
            }
            if (this.successSnackbar != null) {
                this.successSnackbar.dismiss();
            }
            if (this.errorSnackbar != null) {
                this.errorSnackbar.dismiss();
            }
        } else {
            if (this.progress != null) {
                this.progress.setVisibility(View.GONE);
            }
            if (this.sync_layout != null) {
                this.sync_layout.setVisibility(View.VISIBLE);
            }
        }
    }

    private void showSuccess() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        this.successSnackbar = Snackbar.make(findViewById(R.id.syncCoordinatorLayout), R.string.sincronizzazione_completata, Snackbar.LENGTH_INDEFINITE);
        this.successSnackbar.getView().setBackgroundColor(getResources().getColor(android.R.color.holo_green_dark));
        this.successSnackbar.setAction(android.R.string.ok, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (SyncActivity.this.successSnackbar != null) {
                    SyncActivity.this.successSnackbar.dismiss();
                }
            }
        });
        this.successSnackbar.setActionTextColor(getResources().getColor(android.R.color.white));
        this.successSnackbar.show();
    }

    private void sync() {
        Log.d(TAG, "Inizio Sync (completa=" + isSyncCompleta() + ")");
        if (!Utils.isConnected(this.c)) {
            Utils.showToast(this.c, getString(R.string.non_sei_connesso));
            return;
        }
        showProgress(true);
        SyncManager.SyncCallback callback = new SyncManager.SyncCallback() {
            @Override
            public void onSuccess(SyncManager.SyncResult result) {
                if (SyncActivity.this.isFinishing() || SyncActivity.this.isDestroyed()) {
                    return;
                }
                if (SyncActivity.this.sync_time != null) {
                    SyncActivity.this.sync_time.setText(SyncActivity.this.sharedPref.lastSync());
                }
                SyncActivity.this.showProgress(false);
                SyncActivity.this.showSuccess();
            }

            @Override
            public void onError(SyncManager.SyncError error) {
                if (SyncActivity.this.isFinishing() || SyncActivity.this.isDestroyed()) {
                    return;
                }
                if (SyncActivity.this.sync_time != null) {
                    SyncActivity.this.sync_time.setText(SyncActivity.this.sharedPref.lastSync());
                }
                SyncActivity.this.showProgress(false);
                if (error != null && error.stage == SyncManager.Stage.NO_CONNECTION) {
                    Utils.showToast(SyncActivity.this.c, getString(R.string.non_sei_connesso));
                } else if (error != null && error.stage == SyncManager.Stage.BUSY) {
                    Utils.showToast(SyncActivity.this.c, R.string.sincronizzazione_gia_in_corso);
                } else if (error != null && error.stage == SyncManager.Stage.DOWNLOAD) {
                    SyncActivity.this.showErrorDownload();
                } else {
                    SyncActivity.this.showError();
                }
            }
        };

        if (isSyncCompleta()) {
            SyncManager.syncFull(this.c, callback);
        } else {
            SyncManager.syncOrders(this.c, callback);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sync);
        setSupportActionBar((Toolbar) findViewById(R.id.toolbar));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        this.c = this;
        this.sharedPref = new SharedPref(this.c);

        this.progress = (ProgressBar) findViewById(R.id.progressBar);
        this.sync_layout = (RelativeLayout) findViewById(R.id.sync_layout);
        this.sync_button = (Button) findViewById(R.id.sync_button);
        this.sync_orders_button = (Button) findViewById(R.id.sync_orders_button);
        this.sync_time = (TextView) findViewById(R.id.sync_time);

        this.sync_time.setText(this.sharedPref.lastSync());

        this.sync_button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SyncActivity.this.sync_button.setEnabled(false);
                new AlertDialog.Builder(SyncActivity.this.c)
                        .setMessage(R.string.avviare_sincronizzazione_completa)
                        .setNegativeButton(android.R.string.no, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                SyncActivity.this.sync_button.setEnabled(true);
                            }
                        })
                        .setPositiveButton(android.R.string.yes, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                SyncActivity.this.sync_button.setEnabled(true);
                                SyncActivity.this.setSyncCompleta();
                                SyncActivity.this.sync();
                            }
                        })
                        .create()
                        .show();
            }
        });

        this.sync_orders_button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SyncActivity.this.sync_orders_button.setEnabled(false);
                new AlertDialog.Builder(SyncActivity.this.c)
                        .setMessage(R.string.avviare_sincronizzazione_ordini)
                        .setNegativeButton(android.R.string.no, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                SyncActivity.this.sync_orders_button.setEnabled(true);
                            }
                        })
                        .setPositiveButton(android.R.string.yes, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                SyncActivity.this.sync_orders_button.setEnabled(true);
                                SyncActivity.this.setSyncOrdini();
                                SyncActivity.this.sync();
                            }
                        })
                        .create()
                        .show();
            }
        });

        JSONObject auth = this.sharedPref.getAuth();
        boolean canSyncOrders = auth == null
                || "1".equals(auth.optString("app_ordini", "0"))
                || "true".equalsIgnoreCase(auth.optString("app_ordini", "false"));
        this.sync_orders_button.setVisibility(canSyncOrders ? View.VISIBLE : View.GONE);
    }
}
