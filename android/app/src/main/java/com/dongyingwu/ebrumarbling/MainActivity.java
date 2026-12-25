package com.dongyingwu.ebrumarbling;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.webkit.WebViewAssetLoader;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String APP_ORIGIN = "appassets.androidplatform.net";
    private static final String START_URL = "https://" + APP_ORIGIN + "/assets/www/index.html";
    private static final String ALBUM_NAME = "EbruMarbling";
    private static final int REQ_WRITE_STORAGE = 1001;
    private static final int BG_COLOR = Color.parseColor("#111214");

    private WebView webView;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private String pendingDataUrl;
    private String pendingFilename;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG_COLOR);

        webView = new WebView(this);
        webView.setBackgroundColor(BG_COLOR);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        root.addView(webView);
        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets safe = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        configureWebView();
        webView.loadUrl(START_URL);
    }

    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);

        WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .setDomain(APP_ORIGIN)
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.setWebViewClient(new WebViewClient() {
            @Nullable
            @Override
            public WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView view, WebResourceRequest request) {
                String host = request.getUrl().getHost();
                return !APP_ORIGIN.equals(host);
            }
        });

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
    }

    private void savePngToGallery(@NonNull String dataUrl, @NonNull String rawFilename) {
        String filename = sanitizeFilename(rawFilename);
        ioExecutor.execute(() -> {
            try {
                int commaIdx = dataUrl.indexOf(',');
                if (commaIdx < 0) {
                    throw new IOException("Invalid image data");
                }
                String base64 = dataUrl.substring(commaIdx + 1);
                byte[] pngBytes = Base64.decode(base64, Base64.DEFAULT);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    saveViaMediaStore(pngBytes, filename);
                } else {
                    saveViaLegacyStorage(pngBytes, filename);
                }
                notifyJsSaveResult(true, "已保存到相册 Pictures/" + ALBUM_NAME);
            } catch (Exception e) {
                notifyJsSaveResult(false, "保存失败：" + e.getMessage());
            }
        });
    }

    private void saveViaMediaStore(byte[] bytes, String filename) throws IOException {
        ContentResolver resolver = getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, filename);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        values.put(MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + File.separator + ALBUM_NAME);
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new IOException("无法创建相册文件");
        }

        try (OutputStream out = resolver.openOutputStream(uri)) {
            if (out == null) {
                throw new IOException("无法写入相册文件");
            }
            out.write(bytes);
            out.flush();
        } catch (IOException e) {
            resolver.delete(uri, null, null);
            throw e;
        }

        ContentValues done = new ContentValues();
        done.put(MediaStore.Images.Media.IS_PENDING, 0);
        resolver.update(uri, done, null, null);
    }

    @SuppressWarnings("deprecation")
    private void saveViaLegacyStorage(byte[] bytes, String filename) throws IOException {
        File picturesDir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_PICTURES);
        File albumDir = new File(picturesDir, ALBUM_NAME);
        if (!albumDir.exists() && !albumDir.mkdirs()) {
            throw new IOException("无法创建相册目录");
        }

        File outFile = new File(albumDir, filename);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(bytes);
            fos.flush();
        }

        MediaScannerConnection.scanFile(
                this,
                new String[]{outFile.getAbsolutePath()},
                new String[]{"image/png"},
                null
        );
    }

    private String sanitizeFilename(@Nullable String input) {
        String name = (input == null || input.trim().isEmpty())
                ? "ebru-marble-" + System.currentTimeMillis() + ".png"
                : input.trim();
        name = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (!name.toLowerCase().endsWith(".png")) {
            name = name + ".png";
        }
        return name;
    }

    private void notifyJsSaveResult(boolean ok, String message) {
        runOnUiThread(() -> {
            if (webView == null) return;
            String script = "if (window.__onEbruSaveResult) { window.__onEbruSaveResult("
                    + ok + ", " + JSONObject.quote(message) + "); }";
            webView.evaluateJavascript(script, null);
        });
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_WRITE_STORAGE) {
            String data = pendingDataUrl;
            String file = pendingFilename;
            pendingDataUrl = null;
            pendingFilename = null;

            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    && data != null && file != null) {
                savePngToGallery(data, file);
            } else {
                notifyJsSaveResult(false, "未授予存储权限，无法保存图片");
            }
        }
    }

    @Override
    protected void onDestroy() {
        ioExecutor.shutdown();
        if (webView != null) {
            webView.removeJavascriptInterface("AndroidBridge");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private final class AndroidBridge {
        @JavascriptInterface
        public void saveImage(String dataUrl, String filename) {
            if (dataUrl == null || dataUrl.isEmpty()) {
                notifyJsSaveResult(false, "图片数据为空");
                return;
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                    && ContextCompat.checkSelfPermission(
                            MainActivity.this,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                pendingDataUrl = dataUrl;
                pendingFilename = filename;
                runOnUiThread(() -> ActivityCompat.requestPermissions(
                        MainActivity.this,
                        new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                        REQ_WRITE_STORAGE
                ));
                return;
            }
            savePngToGallery(dataUrl, filename);
        }
    }
}
