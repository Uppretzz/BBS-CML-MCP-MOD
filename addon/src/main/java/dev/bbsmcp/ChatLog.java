package dev.bbsmcp;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Ring buffer of recent chat/system lines, filled from Fabric's message events (no Mixin). */
public final class ChatLog {
    private static final int MAX = 200;
    private static final Deque<String> LINES = new ArrayDeque<>();

    private ChatLog() {}

    public static synchronized void add(String line) {
        if (LINES.size() >= MAX) LINES.removeFirst();
        LINES.addLast(line);
    }

    public static synchronized List<String> last(int n) {
        List<String> all = new ArrayList<>(LINES);
        return all.subList(Math.max(0, all.size() - n), all.size());
    }
}
