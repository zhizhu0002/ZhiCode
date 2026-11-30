package com.termux.app.zhicode.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import org.junit.Test;

public class ArchiveLineReaderTest {
    @Test
    public void rejectsOversizedLineBeforeReadingItAll() throws Exception {
        StringReader input = new StringReader("x".repeat(100_000) + "\n");
        ArchiveLineReader reader = new ArchiveLineReader(input, 200_000);

        assertThrows(IOException.class, () -> reader.readLine(32));
        assertTrue(input.skip(100_000) > 0);
    }

    @Test
    public void readsCrLfAndFinalLineWithNoSeparator() throws Exception {
        ArchiveLineReader reader = new ArchiveLineReader(new StringReader("一\r\n\n二"), 100);

        assertEquals("一", reader.readLine(8));
        assertEquals("", reader.readLine(8));
        assertEquals("二", reader.readLine(8));
        assertNull(reader.readLine(8));
    }

    @Test
    public void limitsTotalSizeEvenWhenIndividualLinesFit() {
        ArchiveLineReader reader = new ArchiveLineReader(new StringReader("a\nb\nc\n"), 5);

        assertThrows(IOException.class, () -> {
            while (reader.readLine(4) != null) {}
        });
    }
}
