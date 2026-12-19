package com.liskovsoft.smartyoutubetv2.mobile.diag;

import java.util.List;
import java.util.Map;

/** Pure formatting of the diagnostics text: a few device/app facts, then the recent event log. */
public final class DiagReport {
    /** Most lines of log included. */
    static final int MAX_LINES = 250;

    private DiagReport() {}

    public static String build(Map<String, String> facts, List<String> logLines) {
        StringBuilder sb = new StringBuilder("SmarterTube diagnostics\n\n");
        for (Map.Entry<String, String> e : facts.entrySet()) {
            sb.append(e.getKey()).append(": ").append(DiagSanitizer.clean(e.getValue())).append('\n');
        }
        sb.append("\nRecent events (oldest first):\n");
        int from = Math.max(0, logLines.size() - MAX_LINES);
        if (logLines.isEmpty()) {
            sb.append("(none recorded)\n");
        }
        for (int i = from; i < logLines.size(); i++) {
            sb.append(logLines.get(i)).append('\n');
        }
        return sb.toString();
    }
}
