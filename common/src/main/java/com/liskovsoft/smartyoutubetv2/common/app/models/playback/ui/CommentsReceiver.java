package com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui;

import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;

public interface CommentsReceiver {
    interface Callback {
        void onCommentGroup(CommentGroup commentGroup);
        void onBackup(Backup backup);
        void onSync(CommentItem commentItem);
    }
    interface Backup {}
    void addCommentGroup(CommentGroup commentGroup);
    void loadBackup(Backup backup);
    void sync(CommentItem commentItem);
    void setCallback(Callback callback);
    void onLoadMore(CommentGroup commentGroup);
    void onStart();
    void onCommentClicked(CommentItem commentItem);
    void onCommentLongClicked(CommentItem commentItem);
    void onFinish(Backup backup);
    /** Whether the user can post a top-level comment here (signed in, top-level list). */
    boolean canPost();
    /** Posts a top-level comment. Never retried automatically; {@code callback} is called once on the main thread. */
    void onPostComment(String text, PostCallback callback);
    /** Unsent text, kept while the same video is open so closing the screen doesn't lose it. */
    String getDraft();
    void setDraft(String text);
    interface PostCallback {
        void onPosted();
        void onFailed(String message);
    }
    String getLoadingMessage();
    String getErrorMessage();
}
