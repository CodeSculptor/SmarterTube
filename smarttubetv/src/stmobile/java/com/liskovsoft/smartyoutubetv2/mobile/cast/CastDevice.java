package com.liskovsoft.smartyoutubetv2.mobile.cast;

/** A TV found by DIAL discovery. */
public final class CastDevice {
    public final String name;
    public final String udn;
    /** {@code http://ip:port/apps/YouTube}, the DIAL app resource. */
    public final String appUrl;
    /** False for other DIAL servers on the network (a TV's own cast stack): they may not accept our launch. */
    public final boolean smartTube;

    public CastDevice(String name, String udn, String appUrl, boolean smartTube) {
        this.smartTube = smartTube;
        this.name = name;
        this.udn = udn;
        this.appUrl = appUrl;
    }
}
