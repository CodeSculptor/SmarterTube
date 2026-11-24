package com.liskovsoft.smartyoutubetv2.mobile.cast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

    /** Shape of what our own DialServer (common/) serves. */
    private static final String SMARTTUBE_DD = "<?xml version=\"1.0\"?>
<root xmlns=\"urn:schemas-upnp-org:device-1-0\">
"
            + "  <specVersion><major>1</major><minor>0</minor></specVersion>
  <device>
"
            + "    <deviceType>urn:dial-multiscreen-org:device:dial:1</deviceType>
"
            + "    <friendlyName>SHIELD (SmartTube)</friendlyName>
    <manufacturer>SmartTube</manufacturer>
"
            + "    <modelName>SHIELD Android TV</modelName>
    <UDN>uuid:1111-2222</UDN>
  </device>
</root>";

    /** A TV's own cast stack answering DIAL: has no SmartTube manufacturer, may not know our app resource. */
    private static final String STOCK_DD = "<?xml version=\"1.0\"?>
<root xmlns=\"urn:schemas-upnp-org:device-1-0\">
"
            + "  <device>
    <deviceType>urn:dial-multiscreen-org:device:dial:1</deviceType>
"
            + "    <friendlyName>SHIELD</friendlyName>
    <manufacturer>Google Inc.</manufacturer>
"
            + "    <modelName>Eureka Dongle</modelName>
    <UDN>uuid:3333-4444</UDN>
  </device>
</root>";

    @Test
    public void tellsSmartTubeDialServersFromOtherCastStacks() {
        DialProtocol.Description ours = DialProtocol.parseDescription(SMARTTUBE_DD);
        assertNotNull(ours);
        assertTrue(ours.isSmartTube());
        assertEquals("SmartTube", ours.manufacturer);
        assertEquals("SHIELD Android TV", ours.modelName);

        DialProtocol.Description stock = DialProtocol.parseDescription(STOCK_DD);
        assertNotNull(stock);
        assertFalse(stock.isSmartTube());
        assertEquals("SHIELD", stock.friendlyName);
    }
}
