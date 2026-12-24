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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BufferedTemplateEngineTest {

    private static Service service;

    private static final class Engine extends BufferedTemplateEngine {
        @Override
        protected void render(ModelAndView modelAndView, TemplateOutput output) throws IOException {
            output.write(modelAndView.getModel() + " from " + modelAndView.getViewName());
            if (modelAndView.getViewName().equals("broken")) {
                throw new IOException("half a page");
            }
        }
    }

    @BeforeClass
    public static void setup() {
        service = Service.ignite().port(0);
        TemplateEngine engine = new Engine();
        service.get("/page", (request, response) -> new ModelAndView("日本語 😀", "view"), engine);
        service.get("/large", (request, response) -> new ModelAndView("é".repeat(200_000), "view"), engine);
        service.get("/broken", (request, response) -> new ModelAndView("", "broken"), engine);
        service.get("/read", (request, response) -> new ModelAndView("model", "view"), engine);
        service.get("/replaced", (request, response) -> new ModelAndView("model", "view"), engine);
        service.get("/gzip", (request, response) -> {
            response.header("Content-Encoding", "gzip");
            return new ModelAndView("é".repeat(50_000), "view");
        }, engine);
        service.get("/string", (request, response) -> engine.render(new ModelAndView("model", "view")));
        service.after("/page", (request, response) -> response.header("X-After", "set"));
        service.after("/read", (request, response) -> response.header("X-Body", response.body()));
        service.after("/replaced", (request, response) -> response.body("[" + response.body() + "]"));
        service.afterAfter("/replaced", (request, response) -> response.body("(" + response.body() + ")"));
        service.awaitInitialization();
    }

    @AfterClass
    public static void tearDown() {
        service.stop();
        service.awaitStop();
    }

    @Test
    public void page() throws Exception {
        HttpResponse<byte[]> response = get("/page");
        assertEquals("日本語 😀 from view", text(response));
        assertEquals("text/html;charset=utf-8",
                     response.headers().firstValue("Content-Type").orElseThrow().replace(" ", "").toLowerCase());
        assertEquals("set", response.headers().firstValue("X-After").orElseThrow());
        assertEquals(response.body().length, response.headers().firstValueAsLong("Content-Length").orElseThrow());
    }

    @Test
    public void largePage() throws Exception {
        assertEquals("é".repeat(200_000) + " from view", text(get("/large")));
    }

    @Test
    public void failureWhileRendering_shouldNotSendTheUnfinishedPage() throws Exception {
        HttpResponse<byte[]> response = get("/broken");
        assertEquals(500, response.statusCode());
        assertTrue(text(response), text(response).contains("500 Internal"));
    }

    @Test
    public void filters_canReadAndReplaceThePage() throws Exception {
        HttpResponse<byte[]> response = get("/read");
        assertEquals("model from view", text(response));
        assertEquals("model from view", response.headers().firstValue("X-Body").orElseThrow());
        assertEquals("([model from view])", text(get("/replaced")));
    }

    @Test
    public void gzip() throws Exception {
        HttpResponse<byte[]> response = get("/gzip");
        assertEquals("gzip", response.headers().firstValue("Content-Encoding").orElseThrow());
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(response.body()))) {
            assertEquals("é".repeat(50_000) + " from view", new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Test
    public void renderToString() throws Exception {
        assertEquals("model from view", text(get("/string")));
    }

    private static String text(HttpResponse<byte[]> response) {
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    private static HttpResponse<byte[]> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + service.port() + path))
            .header("Accept-Encoding", "gzip").build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        }
    }
}
