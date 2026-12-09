package com.liskovsoft.smartyoutubetv2.common.misc.comments;

import com.liskovsoft.googlecommon.common.helpers.RetrofitOkHttpHelper;
import com.liskovsoft.googlecommon.common.models.auth.AccessToken;
import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.youtubeapi.auth.V2.AuthService;
import com.liskovsoft.youtubeapi.common.helpers.PostDataHelper;
import com.liskovsoft.youtubeapi.service.YouTubeSignInService;

import java.io.IOException;

import io.reactivex.Completable;
import io.reactivex.schedulers.Schedulers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Posts a top-level comment through the TV client context with the signed-in account. Kept outside
 * MediaServiceCore so the fork carries no extra change there. Sends exactly once: a comment must
 * never be re-sent automatically.
 */
public final class CommentPoster {
    private static final String TAG = CommentPoster.class.getSimpleName();
    private static final String URL = "https://www.youtube.com/youtubei/v1/comment/create_comment";

    private CommentPoster() {
    }

    public static Completable post(String videoId, String text) {
        return Completable.fromAction(() -> send(videoId, text)).subscribeOn(Schedulers.io());
    }

    private static void send(String videoId, String text) {
        YouTubeSignInService signIn = YouTubeSignInService.instance();
        if (!signIn.isSigned()) {
            throw new IllegalStateException("Sign in to post comments");
        }
        signIn.checkAuth(); // refresh the access token if it's stale

        // The shared client adds the authorization header; connection retries are off so the post
        // can't be sent twice.
        OkHttpClient client = RetrofitOkHttpHelper.INSTANCE.getClient().newBuilder()
                .retryOnConnectionFailure(false)
                .build();
        Request request = new Request.Builder()
                .url(URL)
                .post(RequestBody.create(MediaType.parse("application/json"),
                        PostDataHelper.createQueryTV(CommentRequest.bodyData(videoId, text))))
                .build();

        String reason;
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            String content = body != null ? body.string() : null;
            reason = CommentRequest.failureReason(response.code(), content);
            if (reason != null) {
                Log.e(TAG, "Response %s: %s", response.code(), content);
            }
        } catch (IOException e) {
            Log.e(TAG, e.getMessage());
            // The request may have reached YouTube before the connection dropped
            throw new IllegalStateException("No reply from YouTube. Check whether it was posted before trying again");
        }

        if (reason != null) {
            Log.e(TAG, reason);
            logAccountState(signIn);
            throw new IllegalStateException(reason);
        }
    }

    /** Tells a refused post's likely causes apart. Logs permission names and flags only, never tokens. */
    private static void logAccountState(YouTubeSignInService signIn) {
        try {
            YouTubeAccount account = (YouTubeAccount) signIn.getSelectedAccount();
            AccessToken token = AuthService.instance().updateAccessToken(account.getRefreshToken());
            Log.e(TAG, "Granted scope: %s; page id: %s",
                    token != null ? token.getScope() : null, account.getPageIdToken() != null);
        } catch (RuntimeException e) {
            Log.e(TAG, "Account state unavailable: %s", e.getMessage());
        }
    }
}
