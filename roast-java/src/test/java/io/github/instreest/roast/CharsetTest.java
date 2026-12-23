/*
 * This file was added by the roast-java fork of Spark (https://github.com/perwendel/spark) in 2026.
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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

public class CharsetTest {

    private static final String TEXT = "h\u00e9llo w\u00f6rld \u8a66\u9a13";

    private static Service service;

    @BeforeClass
    public static void setup() {
        service = ignite().port(0);
        service.get("/default", (request, response) -> TEXT);
        service.get("/plain", (request, response) -> {
            response.type("text/plain");
            return TEXT;
        });
        service.get("/writer", (request, response) -> {
            response.raw().setContentType("text/plain");
            response.raw().getWriter().write(TEXT);
            response.raw().getWriter().flush();
            return "";
        });
        service.post("/form", (request, response) -> request.queryParams("value"));
        service.post("/body", (request, response) -> request.body());
        service.awaitInitialization();
    }

    @AfterClass
    public static void tearDown() {
        service.stop();
        service.awaitStop();
    }

    private static HttpResponse<byte[]> send(HttpRequest.Builder request) throws Exception {
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + service.port() + path));
    }

    private static String contentType(HttpResponse<?> response) {
        return response.headers().firstValue("Content-Type").orElse(null);
    }

    @Test
    public void bodyOfARoute_isUtf8Html_byDefault() throws Exception {
        HttpResponse<byte[]> response = send(request("/default"));

        Assert.assertEquals("text/html;charset=utf-8", contentType(response));
        Assert.assertEquals(TEXT, new String(response.body(), StandardCharsets.UTF_8));
    }

    @Test
    public void contentTypeSetByTheApplication_isSentAsItIs() throws Exception {
        HttpResponse<byte[]> response = send(request("/plain"));

        Assert.assertEquals("text/plain", contentType(response));
        Assert.assertEquals(TEXT, new String(response.body(), StandardCharsets.UTF_8));
    }

    @Test
    public void writerOfTheRawResponse_writesUtf8AndSaysSo() throws Exception {
        HttpResponse<byte[]> response = send(request("/writer"));

        Assert.assertEquals("text/plain;charset=utf-8", contentType(response));
        Assert.assertEquals(TEXT, new String(response.body(), StandardCharsets.UTF_8));
    }

    @Test
    public void formParameters_areReadAsUtf8() throws Exception {
        String form = "value=" + java.net.URLEncoder.encode(TEXT, StandardCharsets.UTF_8);
        HttpResponse<byte[]> response = send(request("/form")
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form)));

        Assert.assertEquals(TEXT, new String(response.body(), StandardCharsets.UTF_8));
    }

    @Test
    public void requestBodyWithoutCharset_isReadAsUtf8() throws Exception {
        HttpResponse<byte[]> response = send(request("/body")
            .header("Content-Type", "text/plain")
            .POST(HttpRequest.BodyPublishers.ofString(TEXT, StandardCharsets.UTF_8)));

        Assert.assertEquals(TEXT, new String(response.body(), StandardCharsets.UTF_8));
    }
}
