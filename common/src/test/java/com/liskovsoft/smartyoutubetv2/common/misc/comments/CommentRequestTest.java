package com.liskovsoft.smartyoutubetv2.common.misc.comments;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class CommentRequestTest {
    @Test
    public void paramsMatchPubliclyReportedVector() {
        // Vector published in the public MediaServiceCore PR #40 discussion.
        assertEquals("EgtHcDNCUmJOU0xFQSoAUAc%3D", CommentRequest.createCommentParams("Gp3BRbNSLEA"));
    }

    @Test
    public void textIsEscaped() {
        assertEquals("\"hi \\\"you\\\"\\n\\\\ \\u0001\"", CommentRequest.jsonString("hi \"you\"\n\\ \u0001"));
    }

    @Test
    public void bodyCarriesParamsAndText() {
        assertEquals("\"createCommentParams\":\"EgtHcDNCUmJOU0xFQSoAUAc%3D\",\"commentText\":\"hello\"",
                CommentRequest.bodyData("Gp3BRbNSLEA", "hello"));
    }

    @Test
    public void successfulResponse() {
        assertNull(CommentRequest.failureReason(200, "{\"actionResult\":{\"status\":\"STATUS_SUCCEEDED\"}}"));
        assertNull(CommentRequest.failureReason(200, null));
    }

    @Test
    public void rejectedResponses() {
        assertEquals("YouTube didn't accept it",
                CommentRequest.failureReason(200, "{\"actionResult\": {\"status\": \"STATUS_FAILED\"}}"));
        assertEquals("HTTP 403: Request had insufficient authentication scopes.", CommentRequest.failureReason(403,
                "{\"error\":{\"code\":403,\"message\": \"Request had insufficient authentication scopes.\"}}"));
        assertEquals("HTTP 500", CommentRequest.failureReason(500, "oops"));
    }
}
