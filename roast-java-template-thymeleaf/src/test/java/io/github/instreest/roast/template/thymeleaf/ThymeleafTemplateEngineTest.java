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
package io.github.instreest.roast.template.thymeleaf;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;

import org.junit.Test;
import org.thymeleaf.exceptions.TemplateInputException;
import org.thymeleaf.templateresolver.StringTemplateResolver;

import io.github.instreest.roast.ModelAndView;
import io.github.instreest.roast.Service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class ThymeleafTemplateEngineTest {

    private final ThymeleafTemplateEngine engine = new ThymeleafTemplateEngine();

    @Test
    public void shouldRenderAndEscape() {
        assertEquals("<p>日本語 &lt;b&gt;</p>\n",
                     engine.render(new ModelAndView(Map.of("message", "日本語 <b>"), "hello")));
    }

    @Test
    public void ownTemplates() {
        ModelAndView view = new ModelAndView(Map.of("message", "x"), "hello");
        assertEquals("<i>x</i>\n", new ThymeleafTemplateEngine("other/", ".htm").render(view));
        assertEquals("<b>x</b>", new ThymeleafTemplateEngine(new StringTemplateResolver())
            .render(new ModelAndView(Map.of("message", "x"), "<b th:text=\"${message}\"></b>")));
    }

    @Test
    public void locale() {
        ThymeleafTemplateEngine french = new ThymeleafTemplateEngine() {
            @Override
            protected Locale locale(ModelAndView modelAndView) {
                return Locale.FRENCH;
            }
        };
        assertEquals("<p>1 mars</p>\n",
                     french.render(new ModelAndView(Map.of("date", LocalDate.of(2026, 3, 1)), "date")));
    }

    @Test
    public void failures() {
        assertThrows(TemplateInputException.class, () -> engine.render(new ModelAndView(Map.of(), "missing")));
        assertThrows(IllegalArgumentException.class, () -> engine.render(new ModelAndView("no map", "hello")));
    }

    @Test
    public void route() throws Exception {
        Service service = Service.ignite().port(0);
        try (HttpClient client = HttpClient.newHttpClient()) {
            service.get("/", (request, response) -> new ModelAndView(Map.of("message", "é"), "hello"), engine);
            service.awaitInitialization();
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + service.port() + "/")).build();
            assertEquals("<p>é</p>\n", client.send(request, HttpResponse.BodyHandlers.ofString()).body());
        } finally {
            service.stop();
            service.awaitStop();
        }
    }
}
