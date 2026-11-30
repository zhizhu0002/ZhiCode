package com.termux.app.zhicode.storage;

import static org.junit.Assert.assertEquals;

import org.json.JSONObject;
import org.junit.Test;

public class SessionArchiveTimestampTest {
    @Test
    public void keepsDifferentMessageAndSnapshotTimestamps() throws Exception {
        long importedAt = 1820000000000L;
        JSONObject record = new JSONObject().put("timestamp", 1720000000000L).put("created_at", 1720000010000L);

        assertEquals(1720000000000L, SessionArchive.archiveTimestamp(record, "timestamp", importedAt));
        assertEquals(1720000010000L, SessionArchive.archiveTimestamp(record, "created_at", importedAt));
    }

    @Test
    public void fallsBackOnlyWhenOlderArchiveHasNoValidTimestamp() throws Exception {
        assertEquals(123L, SessionArchive.archiveTimestamp(new JSONObject(), "timestamp", 123L));
        assertEquals(123L, SessionArchive.archiveTimestamp(new JSONObject().put("timestamp", -1), "timestamp", 123L));
        assertEquals(0L, SessionArchive.archiveTimestamp(new JSONObject().put("timestamp", 0), "timestamp", 123L));
    }
}
