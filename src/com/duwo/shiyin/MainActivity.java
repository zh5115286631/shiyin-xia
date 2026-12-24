package com.duwo.shiyin;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_PICK = 1001;
    private WebView web;
    private File dir;
    private ValueCallback<Uri[]> pending;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dir = new File(getFilesDir(), "music");
        if (!dir.exists()) dir.mkdirs();

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);

        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                pending = cb;
                openPicker();
                return true;
            }
        });

        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private void openPicker() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(Intent.createChooser(i, "选择音乐"), REQ_PICK);
        } catch (Exception e) {
            Toast.makeText(this, "没有可用的文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req != REQ_PICK) { super.onActivityResult(req, res, data); return; }
        List<Uri> uris = new ArrayList<Uri>();
        if (res == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                for (int i = 0; i < n; i++) uris.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
        }
        List<File> added = new ArrayList<File>();
        for (Uri u : uris) {
            File f = copyIn(u);
            if (f != null) added.add(f);
        }
        if (pending != null) {
            pending.onReceiveValue(uris.isEmpty() ? null : uris.toArray(new Uri[0]));
            pending = null;
        }
        final String js = "window.onNativeImport(" + q(jsonOf(added)) + ")";
        web.post(new Runnable() {
            @Override public void run() { web.evaluateJavascript(js, null); }
        });
    }

    private String displayName(Uri u) {
        Cursor c = null;
        try {
            c = getContentResolver().query(u, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) return c.getString(idx);
            }
        } catch (Exception e) {
        } finally {
            if (c != null) c.close();
        }
        String last = u.getLastPathSegment();
        return last == null ? null : last.replace('/', '_');
    }

    private File copyIn(Uri u) {
        String name = displayName(u);
        if (name == null || name.length() == 0) name = "audio_" + System.currentTimeMillis() + ".mp3";
        name = name.replaceAll("[/\\\\:*?\"<>|]", "_");
        String base = name, ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) { base = name.substring(0, dot); ext = name.substring(dot); }
        File f = new File(dir, name);
        int i = 1;
        while (f.exists()) f = new File(dir, base + "(" + (i++) + ")" + ext);
        InputStream in = null;
        OutputStream out = null;
        try {
            in = getContentResolver().openInputStream(u);
            if (in == null) return null;
            out = new FileOutputStream(f);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
            return f;
        } catch (Exception e) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Exception e) {}
            try { if (out != null) out.close(); } catch (Exception e) {}
        }
    }

    private String jsonOf(List<File> files) {
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (File f : files) {
            String n = f.getName();
            String title = n;
            int d = n.lastIndexOf('.');
            if (d > 0) title = n.substring(0, d);
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"name\":").append(q(n))
              .append(",\"title\":").append(q(title))
              .append(",\"path\":").append(q(f.getAbsolutePath()))
              .append(",\"size\":").append(f.length())
              .append(",\"dur\":0}");
        }
        return sb.append(']').toString();
    }

    private String q(String s) {
        if (s == null) return "\"\"";
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    public class Bridge {

        @JavascriptInterface
        public void pickAudio() {
            runOnUiThread(new Runnable() {
                @Override public void run() { openPicker(); }
            });
        }

        @JavascriptInterface
        public String list() {
            File[] fs = dir.listFiles();
            if (fs == null) return "[]";
            Arrays.sort(fs, new Comparator<File>() {
                @Override public int compare(File a, File b) {
                    return Long.compare(b.lastModified(), a.lastModified());
                }
            });
            List<File> files = new ArrayList<File>();
            for (File f : fs) if (f.isFile()) files.add(f);
            return jsonOf(files);
        }

        @JavascriptInterface
        public boolean del(String path) {
            if (path == null || path.length() == 0) return false;
            File f = new File(path);
            if (!dir.getAbsolutePath().equals(f.getParent())) return false;
            return f.delete();
        }

        @JavascriptInterface
        public String saveBase64(String name, String b64) {
            try {
                if (name == null || name.length() == 0) name = "audio_" + System.currentTimeMillis() + ".mp3";
                name = name.replaceAll("[/\\\\:*?\"<>|]", "_");
                byte[] data = Base64.decode(b64, Base64.DEFAULT);
                File f = new File(dir, name);
                String base = name, ext = "";
                int dot = name.lastIndexOf('.');
                if (dot > 0) { base = name.substring(0, dot); ext = name.substring(dot); }
                int i = 1;
                while (f.exists()) f = new File(dir, base + "(" + (i++) + ")" + ext);
                FileOutputStream out = new FileOutputStream(f);
                out.write(data);
                out.close();
                return f.getAbsolutePath();
            } catch (Exception e) {
                return "";
            }
        }
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK && web != null && web.canGoBack()) {
            web.goBack();
            return true;
        }
        return super.onKeyDown(code, e);
    }
}
