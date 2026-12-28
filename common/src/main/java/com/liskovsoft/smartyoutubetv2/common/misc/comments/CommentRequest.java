package com.liskovsoft.smartyoutubetv2.common.misc.comments;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure (no Android, no network) building blocks of a top-level comment request and the reading of
 * its response.
 */
final class CommentRequest {
    private static final String BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    private static final Pattern ERROR_MESSAGE = Pattern.compile("\"message\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern FAILED_STATUS = Pattern.compile("\"status\"\\s*:\\s*\"STATUS_FAILED\"");

    private CommentRequest() {
    }

    /** The request-specific JSON members that go next to the client context. */
    static String bodyData(String videoId, String text) {
        return "\"createCommentParams\":\"" + createCommentParams(videoId) + "\",\"commentText\":" + jsonString(text);
    }

    /**
     * The TV responses carry no ready-made params, so they are built from the video id: protobuf
     * {@code {2: videoId, 5: {}, 10: 7}}, padded base64, then URL-encoded. Shape as reported in the
     * public MediaServiceCore PR #40.
     */
    static String createCommentParams(String videoId) {
        byte[] id = videoId.getBytes(Charset.forName("UTF-8"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x12); // field 2, length-delimited
        out.write(id.length); // video ids are far below the 1-byte varint limit
        out.write(id, 0, id.length);
        out.write(0x2A); // field 5, length-delimited, empty
        out.write(0);
        out.write(0x50); // field 10, varint
        out.write(7);
        // Only '+', '/' and '=' of the base64 alphabet need URL encoding
        return base64(out.toByteArray()).replace("+", "%2B").replace("/", "%2F").replace("=", "%3D");
    }

    /** JSON string literal, quotes included. */
    static String jsonString(String text) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c < ' ') {
                String hex = "000" + Integer.toHexString(c);
                sb.append("\\u").append(hex.substring(hex.length() - 4));
            } else {
                sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    /** Null when the response means success, otherwise a short reason to show. */
    static String failureReason(int httpCode, String body) {
        boolean httpOk = httpCode >= 200 && httpCode < 300;
        if (httpOk && (body == null || !FAILED_STATUS.matcher(body).find())) {
            return null;
        }
        String reason = httpOk ? "YouTube didn't accept it" : "HTTP " + httpCode;
        Matcher matcher = body != null && !httpOk ? ERROR_MESSAGE.matcher(body) : null;
        if (matcher != null && matcher.find()) {
            reason += ": " + matcher.group(1);
        }
        return reason;
    }

    private static String base64(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i += 3) {
            boolean has1 = i + 1 < bytes.length;
            boolean has2 = i + 2 < bytes.length;
            int b0 = bytes[i] & 0xFF;
            int b1 = has1 ? bytes[i + 1] & 0xFF : 0;
            int b2 = has2 ? bytes[i + 2] & 0xFF : 0;
            sb.append(BASE64.charAt(b0 >> 2));
            sb.append(BASE64.charAt(((b0 & 0x03) << 4) | (b1 >> 4)));
            sb.append(has1 ? BASE64.charAt(((b1 & 0x0F) << 2) | (b2 >> 6)) : '=');
            sb.append(has2 ? BASE64.charAt(b2 & 0x3F) : '=');
        }
        return sb.toString();
    }
}
