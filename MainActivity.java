package at.gjevat1.findemeinandroid;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.text.format.DateUtils;
import android.widget.EditText;
import org.json.JSONObject;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.Toast;

import java.util.UUID;

public class MainActivity extends Activity {
    private static final int LOCATION_PERMISSION_REQUEST = 201;
    private TextView permissionStatus;
    private TextView connection;
    private String deviceId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Pairing.installCrashLogger(this);

        SharedPreferences prefs = getSharedPreferences("device_identity", MODE_PRIVATE);
        deviceId = prefs.getString("device_id", null);
        if (deviceId == null) {
            deviceId = UUID.randomUUID().toString();
            prefs.edit().putString("device_id", deviceId).apply();
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(36), dp(24), dp(24));
        root.setBackgroundColor(Color.rgb(243, 246, 250));

        TextView title = new TextView(this);
        title.setText("Finde mein Android");
        title.setTextColor(Color.rgb(20, 36, 58));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 27);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(title);

        TextView version = new TextView(this);
        version.setText("ANDROID-BEGLEIT-APP · V007");
        version.setTextColor(Color.rgb(39, 104, 216));
        version.setTextSize(12);
        version.setPadding(0, dp(7), 0, dp(24));
        root.addView(version);

        final String lastError = Pairing.lastError(this);
        if (lastError != null) {
            TextView errorText = new TextView(this);
            errorText.setText("Letzter Fehler:\n" + lastError);
            errorText.setTextColor(Color.rgb(170, 40, 40));
            errorText.setTextSize(11);
            errorText.setPadding(dp(14), dp(12), dp(14), dp(12));
            errorText.setBackgroundColor(Color.rgb(253, 236, 236));
            root.addView(errorText);

            Button copyError = new Button(this);
            copyError.setText("Fehler kopieren");
            copyError.setOnClickListener(v -> {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Fehlerprotokoll", lastError));
                    Toast.makeText(this, "Fehler kopiert", Toast.LENGTH_SHORT).show();
                }
            });
            root.addView(copyError);

            Button clearError = new Button(this);
            clearError.setText("Fehlerprotokoll löschen");
            clearError.setOnClickListener(v -> {
                Pairing.clearError(this);
                errorText.setVisibility(android.view.View.GONE);
                copyError.setVisibility(android.view.View.GONE);
                v.setVisibility(android.view.View.GONE);
            });
            root.addView(clearError);
        }

        addHeading(root, "Dieses Gerät");
        TextView identity = new TextView(this);
        identity.setText("Eigene Gerätekennung:\n" + deviceId);
        identity.setTextColor(Color.rgb(54, 69, 88));
        identity.setTextSize(13);
        identity.setPadding(dp(14), dp(14), dp(14), dp(14));
        identity.setBackgroundColor(Color.WHITE);
        root.addView(identity);

        Button copyButton = new Button(this);
        copyButton.setText("Gerätekennung kopieren");
        copyButton.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Gerätekennung", deviceId));
                Toast.makeText(this, "Gerätekennung kopiert", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(copyButton);

        TextView idHint = new TextView(this);
        idHint.setText("Diese Kennung trägst du im Dashboard beim Hinzufügen des Geräts ein.");
        idHint.setTextColor(Color.rgb(105, 119, 138));
        idHint.setTextSize(12);
        idHint.setPadding(0, dp(8), 0, 0);
        root.addView(idHint);

        addHeading(root, "Verbindung zum Dashboard");
        connection = new TextView(this);
        connection.setTextSize(14);
        connection.setPadding(0, 0, 0, dp(12));
        root.addView(connection);

        EditText codeInput = new EditText(this);
        codeInput.setHint("6-stelliger Code aus dem Dashboard");
        codeInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        codeInput.setFilters(new InputFilter[] { new InputFilter.LengthFilter(6) });
        codeInput.setTextColor(Color.rgb(20, 36, 58));
        root.addView(codeInput);

        Button pairButton = new Button(this);
        pairButton.setText("Mit Dashboard koppeln");
        pairButton.setOnClickListener(v -> {
            String code = codeInput.getText().toString().trim();
            if (code.length() != 6) {
                Toast.makeText(this, "Bitte den 6-stelligen Code eingeben", Toast.LENGTH_SHORT).show();
                return;
            }
            pairButton.setEnabled(false);
            new Thread(() -> {
                String message;
                try {
                    JSONObject body = new JSONObject();
                    body.put("code", code);
                    body.put("deviceId", deviceId);
                    body.put("model", Build.MANUFACTURER + " " + Build.MODEL);
                    ServerClient.Result result = ServerClient.post("/api/pair/complete", body, null);
                    if (result.status == 200 && result.body.optBoolean("ok")) {
                        Pairing.prefs(this).edit()
                                .putString(Pairing.KEY_TOKEN, result.body.getString("token"))
                                .putString(Pairing.KEY_NAME, result.body.optString("name", ""))
                                .putLong(Pairing.KEY_LAST_OK, System.currentTimeMillis())
                                .apply();
                        Pairing.schedule(this);
                        message = "Gekoppelt";
                    } else {
                        message = result.body.optString("error", "Fehler " + result.status);
                    }
                } catch (Exception e) {
                    message = "Keine Verbindung zum Server";
                }
                final String shown = message;
                runOnUiThread(() -> {
                    pairButton.setEnabled(true);
                    codeInput.setText("");
                    Toast.makeText(this, shown, Toast.LENGTH_LONG).show();
                    updateConnectionStatus();
                });
            }).start();
        });
        root.addView(pairButton);

        Button testButton = new Button(this);
        testButton.setText("Verbindung testen");
        testButton.setOnClickListener(v -> {
            if (!Pairing.isPaired(this)) {
                Toast.makeText(this, "Noch nicht gekoppelt", Toast.LENGTH_SHORT).show();
                return;
            }
            testButton.setEnabled(false);
            new Thread(() -> {
                boolean ok = Pairing.sendHeartbeat(this);
                runOnUiThread(() -> {
                    testButton.setEnabled(true);
                    Toast.makeText(this, ok && Pairing.isPaired(this) ? "Lebenszeichen gesendet" : (ok ? "Kopplung wurde vom Server abgelehnt" : "Server nicht erreichbar"), Toast.LENGTH_LONG).show();
                    updateConnectionStatus();
                });
            }).start();
        });
        root.addView(testButton);

        Button unpairButton = new Button(this);
        unpairButton.setText("Kopplung auf diesem Gerät lösen");
        unpairButton.setOnClickListener(v -> {
            Pairing.unpair(this);
            Toast.makeText(this, "Kopplung gelöst. Im Dashboard den Eintrag bei Bedarf entfernen.", Toast.LENGTH_LONG).show();
            updateConnectionStatus();
        });
        root.addView(unpairButton);

        addHeading(root, "Standortfreigabe");
        permissionStatus = new TextView(this);
        permissionStatus.setTextColor(Color.rgb(54, 69, 88));
        permissionStatus.setTextSize(14);
        permissionStatus.setPadding(0, 0, 0, dp(12));
        root.addView(permissionStatus);

        Button permissionButton = new Button(this);
        permissionButton.setText("Standortberechtigung freigeben");
        permissionButton.setOnClickListener(v -> requestLocationPermission());
        root.addView(permissionButton);

        TextView note = new TextView(this);
        note.setText("Hinweis: Nach der Kopplung sendet die App etwa alle 15 Minuten ein Lebenszeichen (ohne Standort). Android kann das bei Energiesparmodus verzögern. Die Standortberechtigung wird nur auf deinen Tastendruck abgefragt, ein Standort wird noch nicht übertragen.");
        note.setTextColor(Color.rgb(105, 119, 138));
        note.setTextSize(12);
        note.setPadding(0, dp(22), 0, 0);
        root.addView(note);

        setContentView(root);
        updatePermissionStatus();
        updateConnectionStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (connection != null) {
            Pairing.schedule(this);
            updateConnectionStatus();
        }
    }

    private void updateConnectionStatus() {
        try {
            if (!Pairing.isPaired(this)) {
                connection.setTextColor(Color.rgb(140, 95, 25));
                connection.setText("Noch nicht mit dem Dashboard gekoppelt");
                return;
            }
            String name = Pairing.readString(this, Pairing.KEY_NAME, "");
            long last = Pairing.readLong(this, Pairing.KEY_LAST_OK);
            String when = last == 0 ? "noch keins" : DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
            connection.setTextColor(Color.rgb(28, 122, 62));
            connection.setText("Gekoppelt als \"" + name + "\"\nLetztes Lebenszeichen: " + when);
        } catch (Exception e) {
            Pairing.saveError(this, "Status anzeigen", e);
            connection.setTextColor(Color.rgb(170, 40, 40));
            connection.setText("Status konnte nicht gelesen werden (siehe Fehlerprotokoll beim nächsten Start).");
        }
    }

    private void addHeading(LinearLayout root, String text) {
        TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextColor(Color.rgb(20, 36, 58));
        heading.setTextSize(17);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setPadding(0, dp(22), 0, dp(9));
        root.addView(heading);
    }

    private void requestLocationPermission() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            updatePermissionStatus();
            return;
        }
        requestPermissions(new String[] {
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        }, LOCATION_PERMISSION_REQUEST);
    }

    private void updatePermissionStatus() {
        boolean fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (fine) {
            permissionStatus.setText("Standortberechtigung: erlaubt (genauer Standort)");
        } else if (coarse) {
            permissionStatus.setText("Standortberechtigung: erlaubt (ungefährer Standort)");
        } else {
            permissionStatus.setText("Standortberechtigung: noch nicht erteilt");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            updatePermissionStatus();
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
