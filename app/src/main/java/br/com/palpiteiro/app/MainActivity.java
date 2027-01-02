package br.com.palpiteiro.app;

import android.annotation.SuppressLint;
import com.google.firebase.messaging.FirebaseMessaging;
import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.pm.PackageManager;
import android.os.Build;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ClipData;
import android.database.Cursor;
import android.os.Environment;
import android.provider.Settings;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;
import android.view.WindowInsets;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    private HistoryDbHelper database;
    private WebView view;
    private String pendingCallbackUrl;
    private boolean pageLoaded = false;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        configureNotifications();

        database = new HistoryDbHelper(this);

        importInitialHistory();

        view = new WebView(this);

        WebSettings settings = view.getSettings();

        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);

        settings.setMediaPlaybackRequiresUserGesture(false);

        /*
         * Permite que o WebView carregue os arquivos
         * existentes dentro de android_asset.
         */
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);

        view.addJavascriptInterface(
                new DatabaseBridge(),
                "AndroidDB"
        );

        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(
                    android.webkit.ConsoleMessage consoleMessage) {
                android.util.Log.d(
                        "BRASILEIRAO_JS",
                        "Console " + consoleMessage.messageLevel()
                                + " linha " + consoleMessage.lineNumber()
                                + ": " + consoleMessage.message()
                );
                return true;
            }
        });
        view.setWebViewClient(new android.webkit.WebViewClient() {

            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView webView,
                    android.webkit.WebResourceRequest request) {

                Uri uri = request.getUrl();

                if ("brasileirao2027".equalsIgnoreCase(uri.getScheme())
                        && "login-callback".equalsIgnoreCase(uri.getHost())) {
                    handleDeepLink(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }

                return false;
            }

            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView webView,
                    String url) {

                Uri uri = Uri.parse(url);

                if ("brasileirao2027".equalsIgnoreCase(uri.getScheme())
                        && "login-callback".equalsIgnoreCase(uri.getHost())) {
                    handleDeepLink(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }

                return false;
            }

            @Override
            public void onPageFinished(WebView webView, String url) {
                super.onPageFinished(webView, url);
                pageLoaded = true;
                deliverPendingCallback();
            }
        });

        view.loadUrl(
                "file:///android_asset/index.html"
        );

        view.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(
                    insets.getSystemWindowInsetLeft(),
                    insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),
                    insets.getSystemWindowInsetBottom()
            );
            return insets;
        });

        setContentView(view);

        /*
         * Verifica se o aplicativo foi aberto
         * atravÃ©s do callback do Google.
         */
        handleDeepLink(getIntent());
    }


    /*
     * =========================
     * DEEP LINK / GOOGLE LOGIN
     * =========================
     */

    private void configureNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    "brasileirao_geral",
                    "Brasileirão da Depressão",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            channel.setDescription("Avisos sobre rodadas, palpites e resultados.");

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    1001
            );
        }
    }
    @Override
    protected void onResume() {
        super.onResume();
        if (pageLoaded && view != null) {
            view.postDelayed(() -> view.evaluateJavascript(
                    "if (typeof window.handleUpdateAppResume === 'function') { window.handleUpdateAppResume(); } if (typeof window.refreshCurrentScreen === 'function') { window.refreshCurrentScreen('native-resume'); }",
                    null
            ), 300);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);

        setIntent(intent);

        handleDeepLink(intent);
    }


    private void handleDeepLink(Intent intent) {
        if (intent == null) {
            return;
        }

        Uri uri = intent.getData();
        if (uri == null) {
            return;
        }

        if ("brasileirao2027".equalsIgnoreCase(uri.getScheme())
                && "login-callback".equalsIgnoreCase(uri.getHost())) {

            pendingCallbackUrl = uri.toString();

            String fragment = uri.getFragment() == null ? "" : uri.getFragment();
            android.net.Uri fragmentUri = android.net.Uri.parse(
                    "https://callback.local/?" + fragment
            );

            android.util.Log.d(
                    "BRASILEIRAO_OAUTH",
                    "Callback recebido: scheme=" + uri.getScheme()
                            + ", host=" + uri.getHost()
                            + ", queryHasCode=" + (uri.getQueryParameter("code") != null)
                            + ", queryHasAccessToken=" + (uri.getQueryParameter("access_token") != null)
                            + ", queryHasRefreshToken=" + (uri.getQueryParameter("refresh_token") != null)
                            + ", fragmentHasType=" + (fragmentUri.getQueryParameter("type") != null)
                            + ", fragmentHasAccessToken=" + (fragmentUri.getQueryParameter("access_token") != null)
                            + ", fragmentHasRefreshToken=" + (fragmentUri.getQueryParameter("refresh_token") != null)
            );

            deliverPendingCallback();
        }
    }

    private void deliverPendingCallback() {
        if (view == null || !pageLoaded || pendingCallbackUrl == null) {
            return;
        }

        String callbackUrl = pendingCallbackUrl;
        String escapedUrl = JSONObject.quote(callbackUrl);

        String javascript =
                "(function(url) {" +
                "var tentativas = 0;" +
                "var timer = setInterval(function() {" +
                "tentativas++;" +
                "if (typeof window.handleGoogleCallback === 'function') {" +
                "clearInterval(timer);" +
                "window.handleGoogleCallback(url);" +
                "console.log('Callback de autenticação processado pelo app.');" +
                "} else if (tentativas >= 100) {" +
                "clearInterval(timer);" +
                "console.error('A função de callback não ficou disponível.');" +
                "}" +
                "}, 100);" +
                "})(" + escapedUrl + ");";

        view.evaluateJavascript(javascript, null);

        pendingCallbackUrl = null;
    }
    /*
     * =========================
     * IMPORTAR HISTÃ“RICO
     * =========================
     */

    private void importInitialHistory() {

        if (!database.isEmpty()) {
            return;
        }

        try (
                InputStream input =
                        getAssets().open("historico.json")
        ) {

            ByteArrayOutputStream output =
                    new ByteArrayOutputStream();

            byte[] buffer =
                    new byte[8192];

            int read;

            while (
                    (read = input.read(buffer)) != -1
            ) {

                output.write(
                        buffer,
                        0,
                        read
                );
            }

            JSONObject history =
                    new JSONObject(
                            output.toString(
                                    StandardCharsets.UTF_8.name()
                            )
                    );

            database.importHistory(history);

        } catch (Exception e) {

            Toast.makeText(
                    this,
                    "NÃ£o foi possÃ­vel importar o histÃ³rico.",
                    Toast.LENGTH_LONG
            ).show();
        }
    }


    /*
     * =========================
     * PONTE JAVASCRIPT
     * =========================
     */

    public class DatabaseBridge {

        @JavascriptInterface
        public String getAppVersionName() {
            try {
                android.content.pm.PackageInfo info =
                        getPackageManager().getPackageInfo(getPackageName(), 0);
                return info.versionName == null ? "0.0" : info.versionName;
            } catch (Exception e) {
                android.util.Log.e("BRASILEIRAO_VERSION", "Não foi possível ler a versão instalada.", e);
                return "0.0";
            }
        }

        private long getSavedUpdateDownloadId() {
            return getSharedPreferences("app_update", MODE_PRIVATE).getLong("download_id", -1L);
        }

        @JavascriptInterface
        public boolean startUpdateDownload(String url) {
            try {
                Uri uri = Uri.parse(url);
                String host = uri.getHost();
                boolean allowedHost = "github.com".equalsIgnoreCase(host)
                        || "release-assets.githubusercontent.com".equalsIgnoreCase(host)
                        || "objects.githubusercontent.com".equalsIgnoreCase(host);
                if (!"https".equalsIgnoreCase(uri.getScheme()) || !allowedHost
                        || uri.getUserInfo() != null || uri.getPath() == null
                        || !uri.getPath().contains("/releases/download/")) return false;
                DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                if (manager == null) return false;
                DownloadManager.Request request = new DownloadManager.Request(uri);
                request.setTitle("Brasileirão da Depressão");
                request.setDescription("Baixando atualização do aplicativo");
                request.setMimeType("application/vnd.android.package-archive");
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setAllowedOverMetered(true);
                request.setAllowedOverRoaming(false);
                request.setDestinationInExternalFilesDir(MainActivity.this,
                        Environment.DIRECTORY_DOWNLOADS, "brasileirao-update.apk");
                long previousId = getSavedUpdateDownloadId();
                if (previousId >= 0) manager.remove(previousId);
                long id = manager.enqueue(request);
                getSharedPreferences("app_update", MODE_PRIVATE).edit().putLong("download_id", id).apply();
                return true;
            } catch (Exception e) {
                android.util.Log.e("BRASILEIRAO_UPDATE", "Falha ao iniciar download.", e);
                return false;
            }
        }

        @JavascriptInterface
        public String getUpdateDownloadStatus() {
            JSONObject result = new JSONObject();
            long id = getSavedUpdateDownloadId();
            if (id < 0) {
                try { result.put("status", "none"); } catch (Exception ignored) {}
                return result.toString();
            }
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) {
                try { result.put("status", "failed"); } catch (Exception ignored) {}
                return result.toString();
            }
            Cursor cursor = null;
            try {
                cursor = manager.query(new DownloadManager.Query().setFilterById(id));
                if (cursor == null || !cursor.moveToFirst()) {
                    result.put("status", "failed");
                    return result.toString();
                }
                int status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                long downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                long total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                String state = "running";
                if (status == DownloadManager.STATUS_SUCCESSFUL) state = "successful";
                else if (status == DownloadManager.STATUS_FAILED) state = "failed";
                else if (status == DownloadManager.STATUS_PAUSED) state = "paused";
                else if (status == DownloadManager.STATUS_PENDING) state = "pending";
                result.put("status", state);
                result.put("downloaded", downloaded);
                result.put("total", total);
                result.put("percent", total > 0 ? (int) ((downloaded * 100L) / total) : 0);
            } catch (Exception e) {
                android.util.Log.e("BRASILEIRAO_UPDATE", "Falha ao consultar download.", e);
                try { result.put("status", "failed"); } catch (Exception ignored) {}
            } finally {
                if (cursor != null) cursor.close();
            }
            return result.toString();
        }

        @JavascriptInterface
        public String installDownloadedUpdate() {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        && !getPackageManager().canRequestPackageInstalls()) {
                    Intent settingsIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()));
                    settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(settingsIntent);
                    return "permission_required";
                }
                long id = getSavedUpdateDownloadId();
                if (id < 0) return "failed";
                DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                if (manager == null) return "failed";
                Uri apkUri = manager.getUriForDownloadedFile(id);
                if (apkUri == null) return "failed";
                Intent install = new Intent(Intent.ACTION_INSTALL_PACKAGE);
                install.setDataAndType(apkUri, "application/vnd.android.package-archive");
                install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                install.setClipData(ClipData.newRawUri("APK update", apkUri));
                startActivity(install);
                return "started";
            } catch (Exception e) {
                android.util.Log.e("BRASILEIRAO_UPDATE", "Falha ao abrir instalador.", e);
                return "failed";
            }
        }

        @JavascriptInterface
        public boolean openExternalDownloadUrl(String url) {
            try {
                Uri uri = Uri.parse(url);
                String host = uri.getHost();
                boolean allowedHost = "github.com".equalsIgnoreCase(host)
                        || "release-assets.githubusercontent.com".equalsIgnoreCase(host)
                        || "objects.githubusercontent.com".equalsIgnoreCase(host);
                if (!"https".equalsIgnoreCase(uri.getScheme())
                        || !allowedHost
                        || uri.getUserInfo() != null) {
                    android.util.Log.w("BRASILEIRAO_UPDATE", "URL de download rejeitada.");
                    return false;
                }
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
                return true;
            } catch (Exception e) {
                android.util.Log.e("BRASILEIRAO_UPDATE", "Falha ao abrir instalador.", e);
                return false;
            }
        }

        @JavascriptInterface
        public boolean openExternalAuthUrl(String url) {
            try {
                Uri uri = Uri.parse(url);

                if (!"https".equalsIgnoreCase(uri.getScheme())
                        || !"molcumgrqhmefzdrkrsb.supabase.co".equalsIgnoreCase(uri.getHost())
                        || uri.getPort() != -1
                        || uri.getUserInfo() != null
                        || uri.getFragment() != null
                        || uri.getQuery() == null
                        || uri.getPath() == null
                        || !uri.getPath().equals("/auth/v1/authorize")) {
                    android.util.Log.w("BRASILEIRAO_OAUTH", "URL de autenticação rejeitada.");
                    return false;
                }

                Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                MainActivity.this.startActivity(intent);
                android.util.Log.d("BRASILEIRAO_OAUTH", "Navegador externo iniciado.");
                return true;

            } catch (Exception e) {
                android.util.Log.e("BRASILEIRAO_OAUTH", "Falha ao abrir navegador externo.", e);
                return false;
            }
        }

        /*
         * =========================
         * HISTÃ“RICO
         * =========================
         */

        @JavascriptInterface
        public String getHistory() {

            return database.exportHistoryJson();
        }


        @JavascriptInterface
        public boolean saveResponse(
                String data,
                String email,
                String predictionsJson
        ) {

            try {

                JSONArray predictions =
                        new JSONArray(
                                predictionsJson == null
                                        ? "[]"
                                        : predictionsJson
                        );

                database.insertResponse(
                        data,
                        email,
                        predictions
                );

                return true;

            } catch (Exception e) {

                return false;
            }
        }


        /*
         * =========================
         * CADASTRO
         * =========================
         */

        @JavascriptInterface
        public boolean createUser(
                String email,
                String password,
                String club
        ) {

            return database.createUser(
                    email,
                    password,
                    club
            );
        }


        /*
         * =========================
         * VERIFICAR USUÃRIO
         * =========================
         */

        @JavascriptInterface
        public boolean userExists(
                String email
        ) {

            return database.userExists(email);
        }


        /*
         * =========================
         * LOGIN
         * =========================
         */

        @JavascriptInterface
        public String loginUser(
                String email,
                String password
        ) {

            return database.loginUser(
                    email,
                    password
            );
        }

        @JavascriptInterface
        public void requestFcmToken(String callbackName) {
            if (callbackName == null
                    || !callbackName.matches("[A-Za-z_$][A-Za-z0-9_$]*")) {
                return;
            }

            FirebaseMessaging.getInstance().getToken()
                    .addOnCompleteListener(task -> {
                        String token = null;

                        if (task.isSuccessful() && task.getResult() != null) {
                            token = task.getResult();
                        }

                        final String resultado = token;
                        final String callback = callbackName;

                        runOnUiThread(() -> {
                            if (view != null) {
                                String argumento = resultado == null
                                        ? "null"
                                        : JSONObject.quote(resultado);

                                view.evaluateJavascript(
                                        callback + "(" + argumento + ")",
                                        null
                                );
                            }
                        });
                    });
        }
    }


    /*
     * =========================
     * ENCERRAMENTO
     * =========================
     */

    @Override
    protected void onDestroy() {

        if (database != null) {
            database.close();
        }

        super.onDestroy();
    }
}






