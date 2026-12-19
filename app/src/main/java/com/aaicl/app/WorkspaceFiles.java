package com.aaicl.app;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Private files for a single workspace; all methods serialize access per instance. */
final class WorkspaceFiles {
    static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ENTRIES = 1000;
    private static final Object LOCK = new Object();
    private final File root;

    WorkspaceFiles(File storage, String id) throws IOException {
        if (storage == null || id == null) throw new IllegalArgumentException("Missing workspace");
        try { if (!UUID.fromString(id).toString().equals(id)) throw new IllegalArgumentException(); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Invalid workspace ID"); }
        File parent = new File(storage, "workspace-files");
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create storage");
        File canonicalParent = parent.getCanonicalFile();
        File candidate = new File(canonicalParent, id).getCanonicalFile();
        if (!candidate.getPath().startsWith(canonicalParent.getPath() + File.separator)) throw new IOException("Invalid workspace root");
        if (!candidate.isDirectory() && !candidate.mkdirs()) throw new IOException("Cannot create workspace");
        this.root = candidate;
    }

    private File resolve(String path, boolean allowRoot) throws IOException {
        if (path == null || path.length() > 1024 || path.indexOf('\0') >= 0 || path.indexOf('\\') >= 0 || path.startsWith("/")) throw new IOException("Invalid path");
        if (path.isEmpty()) { if (allowRoot) return root; throw new IOException("A file path is required"); }
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..") || part.startsWith(".aaicl-")) throw new IOException("Invalid path");
        }
        File f = new File(root, path).getCanonicalFile();
        if (!f.getPath().startsWith(root.getPath() + File.separator)) throw new IOException("Path outside workspace");
        return f;
    }

    void write(String path, byte[] content) throws IOException { synchronized (LOCK) {
        if (content == null || content.length > MAX_FILE_BYTES) throw new IOException("Invalid file size");
        File target = resolve(path, false), parent = target.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create directory");
        target = resolve(path, false); parent = target.getParentFile();
        if (target.isDirectory()) throw new IOException("Path is a directory");
        File tmp = File.createTempFile(".aaicl-", ".tmp", parent);
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(content); out.getFD().sync(); }
            if (!tmp.renameTo(target)) throw new IOException("Cannot commit file");
        } finally { if (tmp.exists() && !tmp.delete()) tmp.deleteOnExit(); }
    } }

    byte[] read(String path) throws IOException { synchronized (LOCK) {
        File target = resolve(path, false);
        if (!target.isFile()) throw new IOException("File not found");
        try (FileInputStream in = new FileInputStream(target); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192]; int n, total = 0;
            while ((n = in.read(buf)) != -1) { total += n; if (total > MAX_FILE_BYTES) throw new IOException("File too large"); out.write(buf, 0, n); }
            return out.toByteArray();
        }
    } }

    List<String> list(String path) throws IOException { synchronized (LOCK) {
        File folder = resolve(path == null ? "" : path, true);
        if (!folder.isDirectory()) throw new IOException("Directory not found");
        File[] entries = folder.listFiles(); if (entries == null) throw new IOException("Cannot list directory");
        if (entries.length > MAX_ENTRIES) throw new IOException("Too many entries");
        List<String> result = new ArrayList<>();
        for (File entry : entries) {
            if (entry.getName().startsWith(".aaicl-")) continue;
            File canonical = entry.getCanonicalFile();
            if (!canonical.getPath().startsWith(root.getPath() + File.separator)) continue;
            result.add(entry.getName() + (entry.isDirectory() ? "/" : ""));
        }
        Collections.sort(result); return result;
    } }
}
