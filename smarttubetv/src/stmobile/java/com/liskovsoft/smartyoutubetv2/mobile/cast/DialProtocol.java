package com.liskovsoft.smartyoutubetv2.mobile.cast;

import java.net.URLEncoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure DIAL / SSDP message building and parsing for the "Play on TV" sender (no Android, no sockets,
 * so it is unit-tested). The matching receiver is {@code DialServer} in {@code common/}.
 */
public final class DialProtocol {
    public static final String SSDP_ADDRESS = "239.255.255.250";
    public static final int SSDP_PORT = 1900;
    public static final String DIAL_ST = "urn:dial-multiscreen-org:service:dial:1";
    public static final String APP_NAME = "YouTube";

    private static final Pattern FRIENDLY_NAME = Pattern.compile("<friendlyName>(.*?)</friendlyName>", Pattern.DOTALL);
    private static final Pattern UDN = Pattern.compile("<UDN>\\s*(?:uuid:)?(.*?)\\s*</UDN>", Pattern.DOTALL);
    private static final Pattern MANUFACTURER = Pattern.compile("<manufacturer>(.*?)</manufacturer>", Pattern.DOTALL);
    private static final Pattern MODEL = Pattern.compile("<modelName>(.*?)</modelName>", Pattern.DOTALL);
    private static final Pattern STATE = Pattern.compile("<state>\\s*([a-zA-Z]+)\\s*</state>");

    /** What a TV said about itself in its device description. */
    public static final class Description {
        public final String friendlyName;
        public final String udn;
        public final String manufacturer;
        public final String modelName;

        Description(String friendlyName, String udn, String manufacturer, String modelName) {
            this.friendlyName = friendlyName;
            this.udn = udn;
            this.manufacturer = manufacturer;
            this.modelName = modelName;
        }

        /** True for the DIAL server built into SmartTube (it names itself as manufacturer). */
        public boolean isSmartTube() {
            return manufacturer != null && manufacturer.toLowerCase().contains("smarttube");
        }
    }

    private DialProtocol() {}

    /** The multicast M-SEARCH datagram that asks DIAL devices to answer. */
    public static String searchRequest() {
        return "M-SEARCH * HTTP/1.1\r\n"
                + "HOST: " + SSDP_ADDRESS + ":" + SSDP_PORT + "\r\n"
                + "MAN: \"ssdp:discover\"\r\n"
                + "MX: 2\r\n"
                + "ST: " + DIAL_ST + "\r\n"
                + "\r\n";
    }

    /** Value of a header in an SSDP/HTTP-style message (case-insensitive name), or null. */
    public static String header(String message, String name) {
        if (message == null) {
            return null;
        }
        for (String line : message.split("\r?\n")) {
            int colon = line.indexOf(':');
            if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase(name)) {
                return line.substring(colon + 1).trim();
            }
        }
        return null;
    }

    /**
     * The device-description URL from an SSDP search reply, or null when the datagram is not a reply
     * for DIAL (other UPnP devices answer {@code ssdp:all}-style searches too).
     */
    public static String parseSearchReply(String reply) {
        if (reply == null || !reply.startsWith("HTTP/1.1 200")) {
            return null;
        }
        String st = header(reply, "ST");
        String location = header(reply, "LOCATION");
        if (st == null || !st.equalsIgnoreCase(DIAL_ST) || location == null || !location.startsWith("http")) {
            return null;
        }
        return location;
    }

    /** friendlyName and UDN from {@code dd.xml}; null when the document names no device. */
    public static Description parseDescription(String xml) {
        if (xml == null) {
            return null;
        }
        String name = firstGroup(FRIENDLY_NAME, xml);
        String udn = firstGroup(UDN, xml);
        if (name == null && udn == null) {
            return null;
        }
        String manufacturer = firstGroup(MANUFACTURER, xml);
        String model = firstGroup(MODEL, xml);
        return new Description(name != null ? unescapeXml(name) : "TV", udn,
                manufacturer != null ? unescapeXml(manufacturer) : null, model != null ? unescapeXml(model) : null);
    }

    /** {@code running}, {@code stopped} or null, from {@code GET /apps/YouTube}. */
    public static String parseAppState(String xml) {
        return xml == null ? null : firstGroup(STATE, xml);
    }

    /** Joins the {@code Application-URL} header with the app name, with exactly one slash. */
    public static String appUrl(String applicationUrlHeader) {
        if (applicationUrlHeader == null || applicationUrlHeader.isEmpty()) {
            return null;
        }
        String base = applicationUrlHeader.endsWith("/") ? applicationUrlHeader : applicationUrlHeader + "/";
        return base + APP_NAME;
    }

    /** Body of the launch POST; the TV only reads {@code pairingCode}. */
    public static String launchBody(String pairingCode) {
        return "pairingCode=" + encode(pairingCode) + "&theme=cl&dialLaunch=watch";
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String firstGroup(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private static String unescapeXml(String value) {
        return value.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
    }
}
