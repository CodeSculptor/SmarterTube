package com.liskovsoft.smartyoutubetv2.common.app.views;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

/**
 * MOD (phone): a player view that can play a saved video from files on the device. Only the phone
 * player implements it; a {@link Video} with {@code isLocal} set is offered to it instead of
 * loading stream info.
 */
public interface LocalPlayer {
    /** Start the saved copy of this video. False when there is none to play. */
    boolean openLocal(Video video);

    /** The saved file failed to play. */
    void onLocalError();
}
