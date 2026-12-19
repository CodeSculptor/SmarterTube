package com.liskovsoft.smartyoutubetv2.mobile.diag;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Run with: gradlew :smarttubetv:testStmobileDebugUnitTest --tests "*Diag*" */
public class DiagSanitizerTest {
    @Test
    public void stripsUrlsIdsEmailsAndTokens() {
        String s = DiagSanitizer.clean("failed https://www.youtube.com/watch?v=dQw4w9WgXcQ by me@example.com tok AbCdEfGhIjKlMnOpQrStUvWx12");
        assertFalse(s.contains("youtube"));
        assertFalse(s.contains("dQw4w9WgXcQ"));
        assertFalse(s.contains("example.com"));
        assertFalse(s.contains("AbCdEfGh"));
        assertTrue(s.contains("<url>") && s.contains("<email>") && s.contains("<token>"));
    }

    @Test
    public void cutIdsAfterShortsPathAreRemoved() {
        assertEquals("opened /shorts/<id>", DiagSanitizer.clean("opened /shorts/abcdefghijk"));
    }

    @Test
    public void keepsPlainEventText() {
        String line = "engine error type=1 renderer=0 cause=HttpDataSourceException";
        assertEquals(line, DiagSanitizer.clean(line));
    }

    @Test
    public void oneLineAndCapped() {
        String s = DiagSanitizer.clean("a\nb\r" + new String(new char[500]).replace('\0', 'x') + " tail");
        assertFalse(s.contains("\n"));
        assertTrue(s.length() <= DiagSanitizer.MAX_LINE + 1);
    }

    @Test
    public void reportListsFactsAndOnlyTheNewestLines() {
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("App", "v1");
        String[] lines = new String[DiagReport.MAX_LINES + 5];
        for (int i = 0; i < lines.length; i++) {
            lines[i] = "line" + i;
        }
        String r = DiagReport.build(facts, Arrays.asList(lines));
        assertTrue(r.contains("App: v1"));
        assertFalse(r.contains("line0\n"));
        assertTrue(r.contains("line" + (lines.length - 1)));
        assertTrue(DiagReport.build(facts, Collections.<String>emptyList()).contains("(none recorded)"));
    }
}
