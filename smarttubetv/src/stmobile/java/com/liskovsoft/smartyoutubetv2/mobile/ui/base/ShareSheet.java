package com.liskovsoft.smartyoutubetv2.mobile.ui.base;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * The phone's "Share" chooser (#176): Android's share sheet for the link as text, which is what
 * offers Copy and the messaging apps. Opening the link in another app is an extra entry.
 */
public final class ShareSheet {
    private ShareSheet() {
    }

    public static Intent create(Context context, Uri url) {
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, url.toString());
        Intent chooser = Intent.createChooser(send, context.getText(R.string.share_link));
        chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[] {new Intent(Intent.ACTION_VIEW, url)});
        chooser.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        return chooser;
    }
}
