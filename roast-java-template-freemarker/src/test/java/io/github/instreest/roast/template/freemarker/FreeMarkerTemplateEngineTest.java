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
package io.github.instreest.roast.template.freemarker;

import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import freemarker.cache.StringTemplateLoader;
import freemarker.template.Configuration;

import org.junit.Test;

import io.github.instreest.roast.ModelAndView;
import io.github.instreest.roast.Service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class FreeMarkerTemplateEngineTest {

    public record Page(String message) {
        public String getMessage() {
            return message;
        }
    }

    private final FreeMarkerTemplateEngine engine = new FreeMarkerTemplateEngine();

    @Test
    public void shouldRenderAndEscape() {
        assertEquals("<p>日本語 &lt;b&gt;</p>\n",
                     engine.render(new ModelAndView(Map.of("message", "日本語 <b>"), "hello.ftl")));
        assertEquals("<p>bean</p>\n", engine.render(new ModelAndView(new Page("bean"), "hello.ftl")));
    }

    @Test
    public void ownConfiguration() {
        StringTemplateLoader loader = new StringTemplateLoader();
        loader.putTemplate("text", "Hello ${name}");
        Configuration configuration = new Configuration(Configuration.VERSION_2_3_34);
        configuration.setTemplateLoader(loader);

        assertEquals("Hello <b>", new FreeMarkerTemplateEngine(configuration)
            .render(new ModelAndView(Map.of("name", "<b>"), "text")));
    }

    @Test
    public void failures() {
        assertThrows(IllegalArgumentException.class, () -> engine.render(new ModelAndView(Map.of(), "broken.ftl")));
        assertThrows(UncheckedIOException.class, () -> engine.render(new ModelAndView(Map.of(), "missing.ftl")));
        assertThrows(UncheckedIOException.class,
                     () -> engine.render(new ModelAndView(Map.of(), "../META-INF/MANIFEST.MF")));
    }

    @Test
    public void route() throws Exception {
        Service service = Service.ignite().port(0);
        try (HttpClient client = HttpClient.newHttpClient()) {
            service.get("/:view", (request, response) ->
                new ModelAndView(Map.of("message", "é"), request.params("view").equals("x") ? "broken.ftl" : "hello.ftl"), engine);
            service.awaitInitialization();
            URI uri = URI.create("http://localhost:" + service.port());

            HttpResponse<String> page = client.send(HttpRequest.newBuilder(uri.resolve("/hello")).build(),
                                                    HttpResponse.BodyHandlers.ofString());
            assertEquals("<p>é</p>\n", page.body());

            HttpResponse<String> error = client.send(HttpRequest.newBuilder(uri.resolve("/x")).build(),
                                                     HttpResponse.BodyHandlers.ofString());
            assertEquals(500, error.statusCode());
            assertFalse(error.body(), error.body().contains("start"));
            assertTrue(error.body(), error.body().contains("500"));
        } finally {
            service.stop();
            service.awaitStop();
        }
    }
}
