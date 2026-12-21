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
package io.github.instreest.roast;

import static io.github.instreest.roast.Service.ignite;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Locale;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Checks the Set-Cookie headers that reach the client: of cookies written with cookie options, and of the session
 * cookie.
 */
public class CookieAttributesTest {

    private static Service service;
    private static Service customSession;
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @BeforeClass
    public static void setup() {
        service = ignite().port(0);
        service.get("/options", (request, response) -> {
            response.cookie("theme", "dark", CookieOptions.create().path("/app").domain("example.org").maxAge(3600)
                .secure(true).httpOnly(true).sameSite(SameSite.STRICT));
            return "";
        });
        service.get("/plain", (request, response) -> {
            response.cookie("plain", "1", CookieOptions.create());
            return "";
        });
        service.get("/cross-site", (request, response) -> {
            response.cookie("embedded", "1",
                            CookieOptions.create().secure(true).sameSite(SameSite.NONE).attribute("Partitioned", ""));
            return "";
        });
        service.get("/cross-site-not-secure", (request, response) -> {
            response.cookie("embedded", "1", CookieOptions.create().sameSite(SameSite.NONE));
            return "";
        });
        service.get("/remove", (request, response) -> {
            response.removeCookie("theme", CookieOptions.create().path("/app").domain("example.org").maxAge(3600));
            return "";
        });
        service.get("/long-overload", (request, response) -> {
            response.cookie("old", "1", 60, false, true);
            return "";
        });
        service.get("/session", (request, response) -> {
            request.session(true);
            return "";
        });
        service.awaitInitialization();

        customSession = ignite().port(0)
            .sessionCookie("SID", CookieOptions.create().path("/").httpOnly(false).sameSite(SameSite.STRICT).maxAge(600));
        customSession.get("/session", (request, response) -> {
            request.session(true);
            return "";
        });
        customSession.awaitInitialization();
    }

    @AfterClass
    public static void tearDown() {
        service.stop();
        customSession.stop();
        service.awaitStop();
        customSession.awaitStop();
    }

    private static HttpResponse<String> get(Service target, String path) throws Exception {
        return CLIENT.send(HttpRequest.newBuilder(URI.create("http://localhost:" + target.port() + path)).build(),
                           HttpResponse.BodyHandlers.ofString());
    }

    private static String setCookie(Service target, String path) throws Exception {
        List<String> headers = get(target, path).headers().allValues("Set-Cookie");
        assertEquals(headers.toString(), 1, headers.size());
        return headers.get(0);
    }

    private static void assertHas(String setCookie, String attribute) {
        assertTrue(setCookie, ("; " + setCookie + ";").toLowerCase(Locale.ROOT)
            .contains("; " + attribute.toLowerCase(Locale.ROOT) + ";"));
    }

    private static void assertHasNot(String setCookie, String attributeName) {
        assertFalse(setCookie, setCookie.toLowerCase(Locale.ROOT).contains("; " + attributeName.toLowerCase(Locale.ROOT)));
    }

    @Test
    public void cookieWithOptions() throws Exception {
        String setCookie = setCookie(service, "/options");

        assertTrue(setCookie, setCookie.startsWith("theme=dark;"));
        assertHas(setCookie, "Path=/app");
        assertHas(setCookie, "Domain=example.org");
        assertHas(setCookie, "Max-Age=3600");
        assertHas(setCookie, "Secure");
        assertHas(setCookie, "HttpOnly");
        assertHas(setCookie, "SameSite=Strict");
    }

    @Test
    public void cookieWithoutOptions_hasNoAttributes() throws Exception {
        assertEquals("plain=1", setCookie(service, "/plain"));
    }

    @Test
    public void cookieForCrossSiteUse() throws Exception {
        String setCookie = setCookie(service, "/cross-site");

        assertHas(setCookie, "Secure");
        assertHas(setCookie, "SameSite=None");
        assertHas(setCookie, "Partitioned");
    }

    @Test
    public void sameSiteNoneWithoutSecure_isAnError() throws Exception {
        HttpResponse<String> response = get(service, "/cross-site-not-secure");

        assertEquals(500, response.statusCode());
        assertTrue(response.headers().allValues("Set-Cookie").isEmpty());
    }

    @Test
    public void removeCookieWithOptions_keepsPathAndDomain() throws Exception {
        String setCookie = setCookie(service, "/remove");

        assertTrue(setCookie, setCookie.startsWith("theme=;"));
        assertHas(setCookie, "Path=/app");
        assertHas(setCookie, "Domain=example.org");
        // Jetty writes the removal as a date in the past
        assertTrue(setCookie, setCookie.contains("Max-Age=0") || setCookie.contains("Expires=Thu, 01 Jan 1970"));
        assertHasNot(setCookie, "Max-Age=3600");
    }

    @Test
    public void overloadThatTheWrapperDidNotDelegate() throws Exception {
        String setCookie = setCookie(service, "/long-overload");

        assertTrue(setCookie, setCookie.startsWith("old=1;"));
        assertHas(setCookie, "Max-Age=60");
        assertHas(setCookie, "HttpOnly");
    }

    @Test
    public void sessionCookie_isHttpOnlyAndSameSiteLaxByDefault() throws Exception {
        String setCookie = setCookie(service, "/session");

        assertTrue(setCookie, setCookie.startsWith("JSESSIONID="));
        assertHas(setCookie, "HttpOnly");
        assertHas(setCookie, "SameSite=Lax");
        assertHasNot(setCookie, "Secure");
    }

    @Test
    public void sessionCookie_withNameAndOptions() throws Exception {
        String setCookie = setCookie(customSession, "/session");

        assertTrue(setCookie, setCookie.startsWith("SID="));
        assertHas(setCookie, "Path=/");
        assertHas(setCookie, "SameSite=Strict");
        assertHas(setCookie, "Max-Age=600");
        assertHasNot(setCookie, "HttpOnly");
    }
}
