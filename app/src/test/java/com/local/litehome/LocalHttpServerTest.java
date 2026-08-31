package com.local.litehome;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LocalHttpServerTest {
    @Test public void parsesFormBodyWithUrlEncoding() {
        Map<String, String> parsed = LocalHttpServer.parseFormBody("pin=123456&city=%E5%8C%97%E4%BA%AC&empty=");
        assertEquals("123456", parsed.get("pin"));
        assertEquals("北京", parsed.get("city"));
        assertEquals("", parsed.get("empty"));
    }

    @Test public void parsesFormBodyIgnoringBlankPairs() {
        Map<String, String> parsed = LocalHttpServer.parseFormBody("a=1&&b=2&");
        assertEquals("1", parsed.get("a"));
        assertEquals("2", parsed.get("b"));
        assertEquals(2, parsed.size());
    }

    @Test public void parsesEmptyOrNullFormBody() {
        assertTrue(LocalHttpServer.parseFormBody("").isEmpty());
        assertTrue(LocalHttpServer.parseFormBody(null).isEmpty());
    }

    @Test public void urlDecodeFallsBackToRawValueOnMalformedInput() {
        assertEquals("plain", LocalHttpServer.urlDecode("plain"));
        assertEquals("100%", LocalHttpServer.urlDecode("100%"));
    }

    @Test public void orDefaultReturnsFallbackOnlyForNull() {
        assertEquals("value", LocalHttpServer.orDefault("value", "fallback"));
        assertEquals("fallback", LocalHttpServer.orDefault(null, "fallback"));
        assertEquals("", LocalHttpServer.orDefault("", "fallback"));
    }

    @Test public void extractsBoundaryFromContentTypeHeader() {
        assertEquals("----WebKitFormBoundaryabc123",
                LocalHttpServer.extractBoundary("multipart/form-data; boundary=----WebKitFormBoundaryabc123"));
    }

    @Test public void extractsQuotedBoundary() {
        assertEquals("abc123",
                LocalHttpServer.extractBoundary("multipart/form-data; boundary=\"abc123\"; charset=utf-8"));
    }

    @Test public void returnsNullBoundaryWhenMissingOrNotMultipart() {
        assertNull(LocalHttpServer.extractBoundary("application/x-www-form-urlencoded"));
        assertNull(LocalHttpServer.extractBoundary(null));
    }

    @Test public void parsesMultipartFormDataIntoNamedParts() {
        String boundary = "----Boundary123";
        String body = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"pin\"\r\n\r\n"
                + "654321\r\n"
                + "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"image\"; filename=\"wall.jpg\"\r\n"
                + "Content-Type: image/jpeg\r\n\r\n"
                + "BINARYDATA"
                + "\r\n--" + boundary + "--\r\n";
        Map<String, byte[]> parts = LocalHttpServer.parseMultipart(
                body.getBytes(StandardCharsets.UTF_8), boundary);
        assertEquals("654321", new String(parts.get("pin"), StandardCharsets.UTF_8));
        assertArrayEquals("BINARYDATA".getBytes(StandardCharsets.UTF_8), parts.get("image"));
    }

    @Test public void parseMultipartIgnoresPartsWithoutName() {
        String boundary = "B1";
        String body = "--" + boundary + "\r\nContent-Type: text/plain\r\n\r\nnoname\r\n--" + boundary + "--\r\n";
        Map<String, byte[]> parts = LocalHttpServer.parseMultipart(
                body.getBytes(StandardCharsets.UTF_8), boundary);
        assertTrue(parts.isEmpty());
    }

    @Test public void escapesJsonSpecialCharacters() {
        assertEquals("line1\\nline2", LocalHttpServer.jsonEscape("line1\nline2"));
        assertEquals("quote:\\\"value\\\"", LocalHttpServer.jsonEscape("quote:\"value\""));
        assertEquals("back\\\\slash", LocalHttpServer.jsonEscape("back\\slash"));
    }

    @Test public void jsonEscapeHandlesNull() {
        assertEquals("", LocalHttpServer.jsonEscape(null));
    }

    @Test public void generatesSixDigitPin() {
        String pin = LocalHttpServer.generatePin();
        assertEquals(6, pin.length());
        assertTrue(pin.matches("\\d{6}"));
    }
}
