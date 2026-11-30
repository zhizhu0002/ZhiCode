package com.termux.app.zhicode.storage;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.JSONObject;

final class PiArchiveHistory implements AutoCloseable {
    private static final String SUBDIRECTORY = ".pi/agent/sessions";
    private static final String GUEST_PREFIX = "/root/" + SUBDIRECTORY + "/";
    private static final int MAX_HEADER_CHARS = 256 * 1024;
    private static final int MAX_ENTRY_CHARS = 64 * 1024 * 1024;
    private static final long MAX_TOTAL_CHARS = 512L * 1024 * 1024;

    private final File home;
    private final String sessionId;
    private final String cwd;
    private File temporary;
    private File published;
    private BufferedWriter writer;
    private boolean kept;

    PiArchiveHistory(File home, String sessionId, String cwd) {
        this.home = home;
        this.sessionId = sessionId;
        this.cwd = cwd;
    }

    @FunctionalInterface
    interface EntryConsumer {
        void accept(JSONObject entry) throws Exception;
    }

    static File findSource(File home, List<String> candidates) throws Exception {
        File dir = sessionsDir(home);
        for (int i = candidates.size() - 1; i >= 0; i--) {
            String guestPath = candidates.get(i);
            if (!guestPath.startsWith(GUEST_PREFIX) || !guestPath.endsWith(".jsonl")) continue;
            File source = new File(dir, guestPath.substring(GUEST_PREFIX.length())).getCanonicalFile();
            if (!source.getPath().startsWith(dir.getPath() + File.separator) || !source.isFile()) continue;
            try (InputStreamReader input = open(source)) {
                ArchiveLineReader reader = new ArchiveLineReader(input, MAX_TOTAL_CHARS);
                if (reader.readLine(MAX_HEADER_CHARS) == null) continue;
                String raw;
                while ((raw = reader.readLine(MAX_ENTRY_CHARS)) != null) {
                    if (!raw.isEmpty() && "message".equals(new JSONObject(raw).optString("type"))) return source;
                }
            }
        }
        return null;
    }

    static void read(File source, EntryConsumer consumer) throws Exception {
        try (InputStreamReader input = open(source)) {
            ArchiveLineReader reader = new ArchiveLineReader(input, MAX_TOTAL_CHARS);
            String first = reader.readLine(MAX_HEADER_CHARS);
            if (first == null) throw new IOException("Pi 会话文件为空");
            JSONObject header = new JSONObject(first);
            checkHeader(header);
            consumer.accept(header);
            String raw;
            while ((raw = reader.readLine(MAX_ENTRY_CHARS)) != null) {
                if (raw.isEmpty()) continue;
                JSONObject entry = new JSONObject(raw);
                if ("session".equals(entry.optString("type"))) throw new IOException("Pi 归档包含重复会话头");
                consumer.accept(entry);
            }
        }
    }

    void append(JSONObject entry) throws Exception {
        if (writer == null) {
            checkHeader(entry);
            File dir = sessionsDir(home);
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
                throw new IOException("无法创建 Pi 会话目录");
            }
            temporary = File.createTempFile(".import-pi-", ".part", dir);
            writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(temporary), StandardCharsets.UTF_8));
            entry.put("id", sessionId).put("cwd", cwd);
            entry.remove("parentSession");
        } else if ("session".equals(entry.optString("type"))) {
            throw new IOException("Pi 归档包含重复会话头");
        }
        writer.write(entry.toString());
        writer.write('\n');
    }

    private static void checkHeader(JSONObject entry) throws IOException {
        if (!"session".equals(entry.optString("type")) || entry.optInt("version") <= 0) {
            throw new IOException("Pi 归档缺少会话头");
        }
    }

    String publish() throws IOException {
        if (writer == null) return "";
        writer.close();
        writer = null;
        File target = new File(temporary.getParentFile(), "imported-" + sessionId + ".jsonl");
        if (target.exists() || !temporary.renameTo(target)) throw new IOException("无法保存导入的 Pi 会话");
        temporary = null;
        published = target;
        return GUEST_PREFIX + target.getName();
    }

    void keep() {
        kept = true;
    }

    @Override public void close() throws IOException {
        try {
            if (writer != null) writer.close();
        } finally {
            if (temporary != null) temporary.delete();
            if (!kept && published != null) published.delete();
        }
    }

    private static File sessionsDir(File home) throws IOException {
        File canonicalHome = home.getCanonicalFile();
        File target = new File(canonicalHome, SUBDIRECTORY).getCanonicalFile();
        if (!target.getPath().startsWith(canonicalHome.getPath() + File.separator)) {
            throw new IOException("Pi 会话目录不在容器家目录下");
        }
        return target;
    }

    private static InputStreamReader open(File source) throws IOException {
        return new InputStreamReader(new FileInputStream(source), StandardCharsets.UTF_8);
    }
}
