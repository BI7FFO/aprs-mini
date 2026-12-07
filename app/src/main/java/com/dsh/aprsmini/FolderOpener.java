package com.dsh.aprsmini;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.widget.Toast;

import java.io.File;

/** Opens a Documents folder in a file manager, with SAF as a fallback. */
final class FolderOpener {

    private static final String[] MANAGERS = {
            // DocumentsUI opens a directory URI at that directory.  Some OEM
            // file managers accept the intent but only show Documents root,
            // so they must come after DocumentsUI.
            "com.google.android.documentsui",
            "com.android.documentsui",
            "com.android.filemanager",
            "com.coloros.filemanager",
            "com.oplus.filemanager",
            "com.oplus.filemanagerx",
            "com.miui.fileexplorer",
            "com.sec.android.app.myfiles",
            "com.huawei.hidisk"
    };

    private static final String[] MIMES = {
            "vnd.android.document/directory",
            "resource/folder"
    };

    private FolderOpener() {
    }

    static void open(Activity activity, File folder, String title) {
        if (folder == null) {
            return;
        }
        if (!folder.isDirectory() && !folder.mkdirs()) {
            showPath(activity, folder, title);
            return;
        }
        String absolute = folder.getAbsolutePath().replace('\\', '/');
        String relative = relativePath(absolute);
        if (relative != null) {
            Uri document = DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:" + relative);
            for (String manager : MANAGERS) {
                for (String mime : MIMES) {
                    Intent explicit = new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(document, mime)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            .setPackage(manager);
                    if (tryStart(activity, explicit)) {
                        return;
                    }
                }
            }
            for (String mime : MIMES) {
                Intent implicit = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(document, mime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (tryStart(activity, implicit)) {
                    return;
                }
            }
            if (Build.VERSION.SDK_INT >= 26) {
                // Standard fallback: the system document picker opens at the
                // requested folder even when no file-manager VIEW handler exists.
                Uri tree = DocumentsContract.buildTreeDocumentUri(
                        "com.android.externalstorage.documents", "primary:" + relative);
                Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                        .putExtra(DocumentsContract.EXTRA_INITIAL_URI, tree)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (tryStart(activity, picker)) {
                    return;
                }
            }
        }
        showPath(activity, folder, title);
    }

    private static boolean tryStart(Activity activity, Intent intent) {
        try {
            activity.startActivity(intent);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String relativePath(String absolute) {
        String[] prefixes = {"/storage/emulated/0/", "/sdcard/"};
        for (String prefix : prefixes) {
            if (absolute.startsWith(prefix)) {
                return absolute.substring(prefix.length());
            }
        }
        return null;
    }

    private static void showPath(Activity activity, File folder, String title) {
        String path = folder.getAbsolutePath();
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage("没有找到可打开该文件夹的文件管理器。\n\n" + path)
                .setPositiveButton("复制路径", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(
                            Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText(title, path));
                        Toast.makeText(activity, "路径已复制", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }
}
