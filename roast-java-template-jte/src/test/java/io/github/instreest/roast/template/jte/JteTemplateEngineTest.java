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
package io.github.instreest.roast.template.jte;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Map;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.TemplateException;
import gg.jte.resolve.DirectoryCodeResolver;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import io.github.instreest.roast.ModelAndView;
import io.github.instreest.roast.Service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class JteTemplateEngineTest {

    private static final Path TEMPLATES = Path.of("src/test/jte");

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private final JteTemplateEngine engine = JteTemplateEngine.fromDirectory(TEMPLATES);

    @Test
    public void shouldRenderAndEscape() {
        assertEquals("<p>日本語 &lt;b&gt; – é</p>\n",
                     engine.render(new ModelAndView(Map.of("message", "日本語 <b>"), "hello.jte")));
        assertEquals("<p>value – é</p>\n", engine.render(new ModelAndView("value", "hello.jte")));
    }

    @Test
    public void changedTemplate_shouldBeCompiledAgain() throws Exception {
        Path template = folder.newFile("page.jte").toPath();
        Files.writeString(template, "one");
        JteTemplateEngine own = JteTemplateEngine.fromDirectory(folder.getRoot().toPath());
        assertEquals("one", own.render(new ModelAndView(Map.of(), "page.jte")));

        Files.writeString(template, "two");
        Files.setLastModifiedTime(template, FileTime.fromMillis(System.currentTimeMillis() + 5_000));
        assertEquals("two", own.render(new ModelAndView(Map.of(), "page.jte")));
    }

    @Test
    public void precompiledTemplates() throws Exception {
        // What the build plugin of jte does: puts the compiled templates on the class path
        Path classes = Path.of(JteTemplateEngineTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        TemplateEngine compiler = TemplateEngine.create(new DirectoryCodeResolver(TEMPLATES), classes, ContentType.Html,
                                                        null, "gg.jte.generated.precompiled");
        compiler.setBinaryStaticContent(true);
        compiler.precompileAll();

        assertEquals("<p>x – é</p>\n",
                     JteTemplateEngine.precompiled().render(new ModelAndView(Map.of("message", "x"), "hello.jte")));
    }

    @Test
    public void missingTemplate() {
        assertThrows(TemplateException.class, () -> engine.render(new ModelAndView(Map.of(), "missing.jte")));
    }

    @Test
    public void route() throws Exception {
        Service service = Service.ignite().port(0);
        try (HttpClient client = HttpClient.newHttpClient()) {
            service.get("/", (request, response) -> new ModelAndView(Map.of("message", "é"), "hello.jte"), engine);
            service.awaitInitialization();
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + service.port() + "/")).build();
            assertEquals("<p>é – é</p>\n", client.send(request, HttpResponse.BodyHandlers.ofString()).body());
        } finally {
            service.stop();
            service.awaitStop();
        }
    }
}
