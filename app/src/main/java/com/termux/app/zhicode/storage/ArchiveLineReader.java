package com.termux.app.zhicode.storage;

import java.io.IOException;
import java.io.Reader;

final class ArchiveLineReader {
    private final Reader input;
    private final long maxTotalChars;
    private final char[] buffer = new char[8192];
    private int start;
    private int end;
    private long totalRead;

    ArchiveLineReader(Reader input, long maxTotalChars) {
        this.input = input;
        this.maxTotalChars = maxTotalChars;
    }

    String readLine(int maxLineChars) throws IOException {
        StringBuilder line = new StringBuilder();
        while (true) {
            if (start == end) {
                int count = input.read(buffer);
                if (count < 0) return line.length() == 0 ? null : normalizedLine(line);
                totalRead += count;
                if (totalRead > maxTotalChars) throw new IOException("归档解压后超过大小上限");
                start = 0;
                end = count;
            }
            int next = start;
            while (next < end && buffer[next] != '\n') next++;
            int length = next - start;
            if (length > maxLineChars - line.length()) throw new IOException("归档里有一行过长，已拒绝");
            line.append(buffer, start, length);
            start = next;
            if (next < end) {
                start++;
                return normalizedLine(line);
            }
        }
    }

    private static String normalizedLine(StringBuilder line) {
        int size = line.length();
        if (size > 0 && line.charAt(size - 1) == '\r') line.setLength(size - 1);
        return line.toString();
    }
}
