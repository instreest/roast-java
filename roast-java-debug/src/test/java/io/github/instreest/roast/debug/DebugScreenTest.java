/*
 * Copyright 2026 - roast-java contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.instreest.roast.debug;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import io.github.instreest.roast.Service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DebugScreenTest {

    private static final String[] BROWSER = {"Accept", "text/html,application/xhtml+xml,*/*;q=0.8"};

    private static Service service;
    private static int port;

    @BeforeClass
    public static void setup() {
        System.setProperty(DebugMode.PROPERTY, "true");
        service = Service.ignite().port(0);
        service.internalServerError("<html>custom 500</html>");
        service.exception(UnsupportedOperationException.class, (e, request, response) -> response.body("handled"));
        service.before("/filter", (request, response) -> {
            throw new IllegalStateException("failure of the filter");
        });
        service.get("/fail/:name", (request, response) -> {
            throw new IllegalStateException("<b>failure</b>", new IllegalArgumentException("the reason")); // failing line
        });
        service.get("/handled", (request, response) -> {
            throw new UnsupportedOperationException();
        });
        service.awaitInitialization();
        port = service.port();
    }

    @AfterClass
    public static void tearDown() {
        System.clearProperty(DebugMode.PROPERTY);
        service.stop();
        service.awaitStop();
    }

    @Test
    public void shouldShowExceptionSourceAndRequest() throws Exception {
        HttpResponse<String> response = get("/fail/x%3Ci%3E?q=%3Cscript%3E", BROWSER);
        String page = response.body();

        assertEquals(500, response.statusCode());
        assertEquals("text/html;charset=utf-8",
                     response.headers().firstValue("Content-Type").orElseThrow().replace(" ", "").toLowerCase());
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
        assertContains(page, "java.lang.IllegalStateException");
        assertContains(page, "Caused by java.lang.IllegalArgumentException");
        assertContains(page, "the reason");
        assertContains(page, "<span class=\"failed\">");
        assertContains(page, "// failing line");
        assertContains(page, "/fail/:name");
        // escaped
        assertContains(page, "&lt;b&gt;failure&lt;/b&gt;");
        assertContains(page, "x&lt;i&gt;");
        assertContains(page, "&lt;script&gt;");
        assertFalse(page, page.contains("<b>failure") || page.contains("<script"));
    }

    @Test
    public void shouldShowFailureOfFilter() throws Exception {
        assertContains(get("/filter", BROWSER).body(), "failure of the filter");
    }

    @Test
    public void shouldHideSecrets() throws Exception {
        String page = get("/fail/x?password=hunter2&access_token=hunter3&visible=yes", "Accept", "text/html",
                          "Cookie", "JSESSIONID=hunter4", "Authorization", "Bearer hunter5", "X-Api-Key", "hunter6").body();

        assertContains(page, "visible");
        assertContains(page, "Authorization");
        assertContains(page, DebugPage.MASK);
        assertFalse(page, page.contains("hunter"));
    }

    @Test
    public void handledException_shouldNotShowTheScreen() throws Exception {
        assertEquals("handled", get("/handled", BROWSER).body());
    }

    @Test
    public void clientThatDoesNotAskForHtml_shouldGetTheOrdinaryResponse() throws Exception {
        assertEquals("<html>custom 500</html>", get("/fail/x").body());
        assertEquals("<html>custom 500</html>", get("/fail/x", "Accept", "application/json").body());
    }

    @Test
    public void requestPassedOnByAProxy_shouldGetTheOrdinaryResponse() throws Exception {
        assertEquals("<html>custom 500</html>",
                     get("/fail/x", "Accept", "text/html", "X-Forwarded-For", "203.0.113.7").body());
    }

    private static void assertContains(String page, String expected) {
        assertTrue(expected + " not in: " + page, page.contains(expected));
    }

    private static HttpResponse<String> get(String path, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (headers.length > 0) {
            request.headers(headers);
        }
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
