package com.termux.terminal;

import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;

public class TerminalPasteTest {
    @Test
    public void pasteUsesTheCurrentBracketedModeAndNormalizesLineEndings() {
        ByteArrayOutputStream received = new ByteArrayOutputStream();
        TerminalOutput output = new TerminalOutput() {
            public void write(byte[] bytes, int offset, int count) { received.write(bytes, offset, count); }
            public void titleChanged(String before, String after) {}
            public void onCopyTextToClipboard(String text) {}
            public void onPasteTextFromClipboard() {}
            public void onBell() {}
            public void onColorsChanged() {}
        };
        TerminalEmulator emulator = new TerminalEmulator(output, 80, 24, 8, 16, 100, null);
        emulator.paste("一\n二\r\n三");
        assertEquals("一\r二\r三", new String(received.toByteArray(), StandardCharsets.UTF_8));
        received.reset();
        byte[] enable = "\033[?2004h".getBytes(StandardCharsets.UTF_8);
        emulator.append(enable, enable.length);
        emulator.paste("一\n二");
        assertEquals("\033[200~一\r二\033[201~", new String(received.toByteArray(), StandardCharsets.UTF_8));
    }
}
