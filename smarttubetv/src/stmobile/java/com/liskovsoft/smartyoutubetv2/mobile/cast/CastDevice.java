package com.liskovsoft.smartyoutubetv2.mobile.cast;

/** A TV found by DIAL discovery. */
public final class CastDevice {
    public final String name;
    public final String udn;
    /** {@code http://ip:port/apps/YouTube}, the DIAL app resource. */
    public final String appUrl;

    public CastDevice(String name, String udn, String appUrl) {
        this.name = name;
        this.udn = udn;
        this.appUrl = appUrl;
    }
}
