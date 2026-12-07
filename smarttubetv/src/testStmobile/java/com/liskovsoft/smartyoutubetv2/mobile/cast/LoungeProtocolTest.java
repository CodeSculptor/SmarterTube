package com.liskovsoft.smartyoutubetv2.mobile.cast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.List;
import java.util.Map;

/** Run with: gradlew :smarttubetv:testStmobileDebugUnitTest */
public class LoungeProtocolTest {

    @Test
    public void setPlaylistCarriesVideoAndWholeSeconds() {
        Map<String, String> form = LoungeProtocol.commandForm(LoungeProtocol.setPlaylist("dQw4w9WgXcQ", 83_900), 0);
        assertEquals("1", form.get("count"));
        assertEquals("0", form.get("ofs"));
        assertEquals("setPlaylist", form.get("req0__sc"));
        assertEquals("dQw4w9WgXcQ", form.get("req0_videoId"));
        assertEquals("83", form.get("req0_currentTime"));
        assertEquals("0", form.get("req0_currentIndex"));
    }

    @Test
    public void negativePositionIsClampedToStart() {
        assertEquals("0", LoungeProtocol.setPlaylist("x", -5).get("req0_currentTime"));
        assertEquals("0", LoungeProtocol.seekTo(-1).get("req0_newTime"));
    }

    @Test
    public void transportCommands() {
        assertEquals("pause", LoungeProtocol.simple("pause").get("req0__sc"));
        assertEquals("90", LoungeProtocol.seekTo(90_999).get("req0_newTime"));
        assertEquals("100", LoungeProtocol.setVolume(250).get("req0_volume"));
        assertEquals("0", LoungeProtocol.setVolume(-3).get("req0_volume"));
        assertEquals("7", LoungeProtocol.commandForm(LoungeProtocol.simple("play"), 7).get("ofs"));
    }

    @Test
    public void bindQueriesAreRemoteControlSessions() {
        Map<String, String> q = LoungeProtocol.bindQuery("TOK", "dev-1", "My phone", 1, "zx1");
        assertEquals("REMOTE_CONTROL", q.get("device"));
        assertEquals("TOK", q.get("loungeIdToken"));
        assertEquals("My phone", q.get("name"));
        assertNull(q.get("SID"));

        Map<String, String> stream = LoungeProtocol.streamQuery("TOK", "dev-1", "My phone", "zx", "SID1", "GS1", 5);
        assertEquals("rpc", stream.get("RID"));
        assertEquals("SID1", stream.get("SID"));
        assertEquals("GS1", stream.get("gsessionid"));
        assertEquals("5", stream.get("AID"));
        assertEquals("xmlhttp", stream.get("TYPE"));
    }

    @Test
    public void parsesScreenWithXssiGuard() {
        LoungeProtocol.Screen s = LoungeProtocol.parseScreen(")]}\n{\"screen\":{\"screenId\":\"scr\",\"loungeToken\":\"tok\",\"name\":\"TV\"}}");
        assertNotNull(s);
        assertEquals("scr", s.screenId);
        assertEquals("tok", s.loungeToken);
        assertEquals("TV", s.name);
        assertNull(LoungeProtocol.parseScreen("{\"error\":\"nope\"}"));
        assertNull(LoungeProtocol.parseScreen("{\"screen\":{\"screenId\":\"scr\"}}"));
        assertNull(LoungeProtocol.parseScreen("garbage"));
        assertNull(LoungeProtocol.parseScreen(null));
    }

    @Test
    public void parsesRefreshedToken() {
        assertEquals("T2", LoungeProtocol.parseToken("{\"screens\":[{\"screenId\":\"a\",\"loungeToken\":\"T2\",\"expiration\":1}]}"));
        assertNull(LoungeProtocol.parseToken("{\"screens\":[]}"));
        assertNull(LoungeProtocol.parseToken("{}"));
    }

    @Test
    public void parsesSessionIdsFromBindReply() {
        String reply = "92\n[[0,[\"c\",\"SID123\",\"\",8]]\n,[1,[\"S\",\"GS456\"]]\n]\n";
        List<LoungeProtocol.Event> events = new LoungeProtocol.EventStreamParser().feed(reply);
        assertEquals(2, events.size());
        assertEquals("c", events.get(0).name);
        assertEquals("SID123", events.get(0).stringArg(0));
        assertEquals("S", events.get(1).name);
        assertEquals("GS456", events.get(1).stringArg(0));
    }

    @Test
    public void parsesStateEventsSplitAcrossChunks() {
        String stream = "120\n[[5,[\"onStateChange\",{\"currentTime\":\"12.5\",\"state\":\"2\",\"duration\":\"300\"}]]]\n"
                + "40\n[[6,[\"onVolumeChanged\",{\"volume\":\"35\",\"muted\":\"false\"}]]]\n";
        LoungeProtocol.EventStreamParser parser = new LoungeProtocol.EventStreamParser();
        int cut = 37; // inside the first block, inside a string
        List<LoungeProtocol.Event> first = parser.feed(stream.substring(0, cut));
        assertEquals(0, first.size());
        List<LoungeProtocol.Event> rest = parser.feed(stream.substring(cut));
        assertEquals(2, rest.size());

        LoungeProtocol.Event state = rest.get(0);
        assertEquals("onStateChange", state.name);
        assertEquals(5, state.index);
        assertEquals(12_500, state.millis("currentTime"));
        assertEquals(300_000, state.millis("duration"));
        assertEquals(LoungeProtocol.STATE_PAUSED, state.intValue("state", -1));
        assertEquals(-1, state.millis("missing"));

        assertEquals(35, rest.get(1).intValue("volume", -1));
    }

    @Test
    public void bracketsInsideStringsDoNotConfuseTheParser() {
        String stream = "[[1,[\"nowPlaying\",{\"videoId\":\"abc\",\"title\":\"a ] b [ \\\" c\",\"state\":\"1\"}]]]\n[[2,[\"noop\"]]]\n";
        List<LoungeProtocol.Event> events = new LoungeProtocol.EventStreamParser().feed(stream);
        assertEquals(2, events.size());
        assertEquals("nowPlaying", events.get(0).name);
        assertEquals("abc", events.get(0).payload.optString("videoId"));
        assertEquals("noop", events.get(1).name);
        assertNull(events.get(1).payload);
    }

    @Test
    public void malformedBlockIsSkippedAndNextOneParses() {
        List<LoungeProtocol.Event> events = new LoungeProtocol.EventStreamParser()
                .feed("[[1,[\"x\",}]]]\n[[2,[\"noop\"]]]\n");
        assertEquals(1, events.size());
        assertEquals("noop", events.get(0).name);
    }
}
