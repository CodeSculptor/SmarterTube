package com.liskovsoft.smartyoutubetv2.mobile.cast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Run with: gradlew :smarttubetv:testStmobileDebugUnitTest */
public class DialProtocolTest {
    // Exactly what common/.../DialServer.answerSearch() sends.
    private static final String TV_REPLY = "HTTP/1.1 200 OK\r\n"
            + "CACHE-CONTROL: max-age=1800\r\nEXT:\r\n"
            + "LOCATION: http://192.168.1.20:8090/dd.xml\r\n"
            + "SERVER: Linux/12 UPnP/1.0 SmartTube/1.0\r\n"
            + "ST: urn:dial-multiscreen-org:service:dial:1\r\n"
            + "USN: uuid:abc::urn:dial-multiscreen-org:service:dial:1\r\n"
            + "BOOTID.UPNP.ORG: 1\r\n\r\n";

    @Test
    public void searchRequestAsksForDial() {
        String request = DialProtocol.searchRequest();
        assertTrue(request.startsWith("M-SEARCH * HTTP/1.1\r\n"));
        assertEquals("urn:dial-multiscreen-org:service:dial:1", DialProtocol.header(request, "st"));
        assertEquals("\"ssdp:discover\"", DialProtocol.header(request, "MAN"));
        assertTrue(request.endsWith("\r\n\r\n"));
    }

    @Test
    public void parsesLocationFromTvReply() {
        assertEquals("http://192.168.1.20:8090/dd.xml", DialProtocol.parseSearchReply(TV_REPLY));
    }

    @Test
    public void ignoresOtherDevicesAndNoise() {
        assertNull(DialProtocol.parseSearchReply(TV_REPLY.replace("ST: urn:dial-multiscreen-org:service:dial:1", "ST: urn:schemas-upnp-org:device:MediaRenderer:1")));
        assertNull(DialProtocol.parseSearchReply("NOTIFY * HTTP/1.1\r\nST: urn:dial-multiscreen-org:service:dial:1\r\n\r\n"));
        assertNull(DialProtocol.parseSearchReply(null));
        assertNull(DialProtocol.parseSearchReply(TV_REPLY.replace("LOCATION: http", "LOCATION: ftp")));
    }

    @Test
    public void parsesDeviceDescription() {
        String xml = "<?xml version=\"1.0\"?>\n<root xmlns=\"urn:schemas-upnp-org:device-1-0\">\n<device>\n"
                + "<friendlyName>Living room &amp; TV (SmartTube)</friendlyName>\n<UDN>uuid:1234-abcd</UDN>\n</device></root>";
        DialProtocol.Description d = DialProtocol.parseDescription(xml);
        assertNotNull(d);
        assertEquals("Living room & TV (SmartTube)", d.friendlyName);
        assertEquals("1234-abcd", d.udn);
        assertNull(DialProtocol.parseDescription("<html/>"));
        assertNull(DialProtocol.parseDescription(null));
    }

    @Test
    public void parsesAppStateAndUrl() {
        assertEquals("running", DialProtocol.parseAppState("<service><name>YouTube</name><state>running</state></service>"));
        assertNull(DialProtocol.parseAppState("<service/>"));
        assertEquals("http://1.2.3.4:8090/apps/YouTube", DialProtocol.appUrl("http://1.2.3.4:8090/apps/"));
        assertEquals("http://1.2.3.4:8090/apps/YouTube", DialProtocol.appUrl("http://1.2.3.4:8090/apps"));
        assertNull(DialProtocol.appUrl(null));
    }

    @Test
    public void launchBodyCarriesEncodedPairingCode() {
        assertEquals("pairingCode=a-b%2Bc&theme=cl&dialLaunch=watch", DialProtocol.launchBody("a-b+c"));
    }
}
