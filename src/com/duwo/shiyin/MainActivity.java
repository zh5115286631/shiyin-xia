package com.duwo.shiyin;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int REQ_PICK = 1001;
    private static final int REQ_TREE = 1002;

    private WebView web;
    private File dir;
    private ValueCallback<Uri[]> pending;
    private SharedPreferences sp;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("shiyin", MODE_PRIVATE);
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
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                try {
                    v.evaluateJavascript(readAsset("folder-setting.js"), null);
                } catch (Exception e) {
                }
            }
        });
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

    private String readAsset(String n) {
        try {
            InputStream in = getAssets().open(n);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return "0";
        }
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

    private void openFolderPicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            startActivityForResult(i, REQ_TREE);
        } catch (Exception e) {
            Toast.makeText(this, "系统不支持文件夹选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_PICK) {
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
            return;
        }
        if (req == REQ_TREE) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                Uri u = data.getData();
                try {
                    getContentResolver().takePersistableUriPermission(u,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception e) {
                }
                sp.edit().putString("tree", u.toString()).apply();
            }
            final String js = "window.onFolderChanged(" + q(folderName()) + ")";
            web.post(new Runnable() {
                @Override public void run() { web.evaluateJavascript(js, null); }
            });
            return;
        }
        super.onActivityResult(req, res, data);
    }

    private String folderName() {
        String s = sp.getString("tree", "");
        if (s.length() == 0) return "";
        try {
            Uri tree = Uri.parse(s);
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            Cursor c = getContentResolver().query(doc,
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) return c.getString(0);
                } finally {
                    c.close();
                }
            }
        } catch (Exception e) {
        }
        return "已选文件夹";
    }

    private String uniqueName(Uri tree, String tid, String name) {
        Set<String> have = new HashSet<String>();
        try {
            Uri child = DocumentsContract.buildChildDocumentsUriUsingTree(tree, tid);
            Cursor c = getContentResolver().query(child,
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
            if (c != null) {
                while (c.moveToNext()) have.add(c.getString(0));
                c.close();
            }
        } catch (Exception e) {
        }
        if (!have.contains(name)) return name;
        String base = name, ext = "";
        int d = name.lastIndexOf('.');
        if (d > 0) { base = name.substring(0, d); ext = name.substring(d); }
        int i = 1;
        String n;
        do { n = base + "(" + (i++) + ")" + ext; } while (have.contains(n));
        return n;
    }

    private String mimeOf(String name) {
        String l = name.toLowerCase();
        if (l.endsWith(".mp3")) return "audio/mpeg";
        if (l.endsWith(".m4a") || l.endsWith(".aac")) return "audio/mp4";
        if (l.endsWith(".flac")) return "audio/flac";
        if (l.endsWith(".wav")) return "audio/wav";
        if (l.endsWith(".ogg") || l.endsWith(".opus")) return "audio/ogg";
        return "audio/mpeg";
    }

    private boolean exportToFolder(String name, byte[] data) {
        String s = sp.getString("tree", "");
        if (s.length() == 0) return false;
        try {
            Uri tree = Uri.parse(s);
            String tid = DocumentsContract.getTreeDocumentId(tree);
            Uri dirUri = DocumentsContract.buildDocumentUriUsingTree(tree, tid);
            Uri f = DocumentsContract.createDocument(getContentResolver(), dirUri, mimeOf(name), uniqueName(tree, tid, name));
            if (f == null) return false;
            OutputStream os = getContentResolver().openOutputStream(f);
            if (os == null) return false;
            os.write(data);
            os.flush();
            os.close();
            return true;
        } catch (Exception e) {
            return false;
        }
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
        public String folder() {
            return folderName();
        }

        @JavascriptInterface
        public void chooseFolder() {
            runOnUiThread(new Runnable() {
                @Override public void run() { openFolderPicker(); }
            });
        }

        @JavascriptInterface
        public void resetFolder() {
            sp.edit().remove("tree").apply();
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
                exportToFolder(f.getName(), data);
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
