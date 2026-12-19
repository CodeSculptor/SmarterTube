package com.liskovsoft.smartyoutubetv2.mobile.stats;

import android.content.Context;
import android.os.Build;
import android.text.TextUtils;

import com.liskovsoft.smartyoutubetv2.tv.BuildConfig;
import com.liskovsoft.smartyoutubetv2.tv.R;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Uploads a diagnostics report the user has just reviewed and confirmed ("Send diagnostics" in
 * About) to the stats Worker's {@code /report}, which answers with a short code. Independent of the
 * anonymous-stats consent: it only ever runs from that explicit button. Bare OkHttp, no cookies or
 * auth headers, no install id.
 */
public final class DiagUpload {
    public interface Callback {
        /** The code, or null if the upload failed. */
        void done(String code);
    }

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor();

    private DiagUpload() {}

    public static boolean isConfigured(Context context) {
        return !TextUtils.isEmpty(endpoint(context));
    }

    public static void send(Context context, String text, Callback callback) {
        final String url = endpoint(context);
        sExecutor.execute(() -> callback.done(post(url + "/report", text)));
    }

    private static String post(String url, String text) {
        try {
            String body = new JSONObject()
                    .put("v", BuildConfig.VERSION_NAME)
                    .put("sdk", Build.VERSION.SDK_INT)
                    .put("device", Build.MANUFACTURER + " " + Build.MODEL)
                    .put("text", text)
                    .toString();
            OkHttpClient client = new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .build();
            Request request = new Request.Builder().url(url).header("User-Agent", "SmarterTube")
                    .post(RequestBody.create(JSON, body)).build();
            try (Response response = client.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    return null;
                }
                String code = new JSONObject(response.body().string()).optString("code", "");
                return code.matches("[A-Z0-9]{3}-[A-Z0-9]{3}") ? code : null;
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static String endpoint(Context context) {
        String url = context.getString(R.string.mobile_stats_endpoint).trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
