package com.termux.app.zhicode.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PiArchiveHistoryTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void importPublishesIndependentHistoryWithoutChangingOriginal() throws Exception {
        File home = tmp.newFolder();
        File directory = new File(home, ".pi/agent/sessions");
        assertTrue(directory.mkdirs());
        File original = new File(directory, "original.jsonl");
        String source = "{\"type\":\"session\",\"version\":3,\"id\":\"original\",\"cwd\":\"/root\",\"parentSession\":\"old.jsonl\"}\n"
                + "{\"type\":\"message\",\"id\":\"abc\",\"message\":{\"role\":\"user\",\"content\":\"hello\"}}\n";
        Files.writeString(original.toPath(), source);

        String path;
        try (PiArchiveHistory history = new PiArchiveHistory(home, "new", "/root/imported")) {
            PiArchiveHistory.read(original, history::append);
            path = history.publish();
            history.keep();
        }

        File fork = PiArchiveHistory.findSource(home, List.of(path));
        assertNotEquals(original, fork);
        var lines = Files.readAllLines(fork.toPath());
        JSONObject header = new JSONObject(lines.get(0));
        assertEquals("new", header.getString("id"));
        assertEquals("/root/imported", header.getString("cwd"));
        assertFalse(header.has("parentSession"));
        assertEquals("abc", new JSONObject(lines.get(1)).getString("id"));
        assertEquals(source, Files.readString(original.toPath()));
    }

    @Test
    public void removesAnUncommittedCopyAndRejectsPathOutsideSessions() throws Exception {
        File home = tmp.newFolder();
        try (PiArchiveHistory history = new PiArchiveHistory(home, "discard", "/root")) {
            history.append(new JSONObject().put("type", "session").put("version", 3));
            history.append(new JSONObject().put("type", "message"));
            history.publish();
        }
        assertFalse(new File(home, ".pi/agent/sessions/imported-discard.jsonl").exists());
        assertNull(PiArchiveHistory.findSource(home, List.of("/root/other.jsonl")));
        try (PiArchiveHistory history = new PiArchiveHistory(home, "bad", "/root")) {
            assertThrows(IOException.class, () -> history.append(new JSONObject().put("type", "message")));
        }
    }
}
