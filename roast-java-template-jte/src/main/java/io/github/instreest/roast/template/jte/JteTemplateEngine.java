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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.resolve.DirectoryCodeResolver;

import io.github.instreest.roast.BufferedTemplateEngine;
import io.github.instreest.roast.ModelAndView;
import io.github.instreest.roast.TemplateOutput;

/**
 * Renders jte templates. The name of the view is the name of the template, such as "hello.jte". The model is a Map with
 * the parameters of the template, or the value of its only parameter.
 */
public class JteTemplateEngine extends BufferedTemplateEngine {

    private final TemplateEngine templateEngine;

    /**
     * Uses an engine that is already configured.
     *
     * @param templateEngine the engine
     */
    public JteTemplateEngine(TemplateEngine templateEngine) {
        this.templateEngine = templateEngine;
    }

    /**
     * For production: uses templates that the build has compiled (jte-maven-plugin or the Gradle plugin of jte) and that
     * are on the class path. Values are escaped for HTML.
     *
     * @return the engine
     */
    public static JteTemplateEngine precompiled() {
        return new JteTemplateEngine(TemplateEngine.createPrecompiled(ContentType.Html));
    }

    /**
     * For development: compiles templates when they are used and again when they have changed. Needs the dependency
     * gg.jte:jte and a JDK. Values are escaped for HTML.
     *
     * @param directory the directory of the templates, such as src/main/jte
     * @return the engine
     */
    public static JteTemplateEngine fromDirectory(Path directory) {
        Path classes;
        try {
            // A directory of its own: jte loads and runs what is in it
            classes = Files.createTempDirectory("roast-jte");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        TemplateEngine engine = TemplateEngine.create(new DirectoryCodeResolver(directory), classes, ContentType.Html);
        // Static parts are encoded once instead of with every page
        engine.setBinaryStaticContent(true);
        return new JteTemplateEngine(engine);
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void render(ModelAndView modelAndView, TemplateOutput output) {
        gg.jte.TemplateOutput jteOutput = new JteOutput(output);
        if (modelAndView.getModel() instanceof Map<?, ?> parameters) {
            templateEngine.render(modelAndView.getViewName(), (Map<String, Object>) parameters, jteOutput);
        } else {
            templateEngine.render(modelAndView.getViewName(), modelAndView.getModel(), jteOutput);
        }
    }

    private record JteOutput(TemplateOutput output) implements gg.jte.TemplateOutput {

        @Override
        public void writeContent(String value) {
            output.write(value);
        }

        @Override
        public void writeContent(String value, int beginIndex, int endIndex) {
            output.write(value, beginIndex, endIndex - beginIndex);
        }

        @Override
        public void writeBinaryContent(byte[] value) {
            output.writeUtf8(value);
        }
    }
}
