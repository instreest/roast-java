/*
 * Copyright 2013 - Per Wendel
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original source of spark-template-engines
 * (https://github.com/perwendel/spark-template-engines) by the roast-java fork in 2026:
 * renamed from FreeMarkerEngine, renders to a TemplateOutput, escapes HTML, FreeMarker 2.3.35.
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.template.freemarker;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import freemarker.core.HTMLOutputFormat;
import freemarker.core.TemplateClassResolver;
import freemarker.template.Configuration;
import freemarker.template.TemplateException;
import freemarker.template.TemplateExceptionHandler;

import io.github.instreest.roast.BufferedTemplateEngine;
import io.github.instreest.roast.ModelAndView;
import io.github.instreest.roast.TemplateOutput;

/**
 * Renders FreeMarker templates. The name of the view is the name of the template, such as "hello.ftlh"; the model is a
 * Map or a bean.
 * <p>
 * The name of the view must not be taken from the request: it selects the file that is rendered.
 *
 * @author Alex
 * @author Per Wendel
 */
public class FreeMarkerTemplateEngine extends BufferedTemplateEngine {

    private static final String DEFAULT_DIRECTORY = "templates";

    private final Configuration configuration;

    /**
     * Uses the templates in the directory "templates" of the class path. Values are escaped for HTML.
     */
    public FreeMarkerTemplateEngine() {
        this(createDefaultConfiguration());
    }

    /**
     * Uses the configuration, which then decides about everything, including escaping.
     *
     * @param configuration the FreeMarker configuration
     */
    public FreeMarkerTemplateEngine(Configuration configuration) {
        this.configuration = configuration;
    }

    @Override
    protected void render(ModelAndView modelAndView, TemplateOutput output) throws IOException {
        try {
            configuration.getTemplate(modelAndView.getViewName()).process(modelAndView.getModel(), output);
        } catch (TemplateException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static Configuration createDefaultConfiguration() {
        Configuration configuration = new Configuration(Configuration.VERSION_2_3_34);
        ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
        configuration.setClassLoaderForTemplateLoading(
            classLoader != null ? classLoader : FreeMarkerTemplateEngine.class.getClassLoader(), DEFAULT_DIRECTORY);
        configuration.setDefaultEncoding(StandardCharsets.UTF_8.name());
        configuration.setOutputEncoding(StandardCharsets.UTF_8.name());
        // Without it only templates with the extension .ftlh are escaped
        configuration.setOutputFormat(HTMLOutputFormat.INSTANCE);
        // The exception is handled by Roast. The default of FreeMarker also prints it into the page.
        configuration.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        configuration.setLogTemplateExceptions(false);
        configuration.setWrapUncheckedExceptions(true);
        // Templates can not create objects that run commands
        configuration.setNewBuiltinClassResolver(TemplateClassResolver.SAFER_RESOLVER);
        return configuration;
    }
}
