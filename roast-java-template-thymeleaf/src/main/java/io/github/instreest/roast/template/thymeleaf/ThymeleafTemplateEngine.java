/*
 * Copyright 2015 - Per Wendel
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
 * renders to a TemplateOutput, UTF-8 templates, Thymeleaf 3.1 (which contains the Java 8 time dialect).
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.template.thymeleaf;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templateresolver.ITemplateResolver;

import io.github.instreest.roast.BufferedTemplateEngine;
import io.github.instreest.roast.ModelAndView;
import io.github.instreest.roast.TemplateOutput;

/**
 * Renders Thymeleaf templates. The name of the view is the name of the template without its extension; the model is a
 * Map.
 * <p>
 * The name of the view must not be taken from the request: it selects the file that is rendered.
 *
 * @author David Vaillant https://github.com/dvaillant
 * @author Maarten Mulders https://github.com/mthmulders
 */
public class ThymeleafTemplateEngine extends BufferedTemplateEngine {

    private static final String DEFAULT_PREFIX = "templates/";
    private static final String DEFAULT_SUFFIX = ".html";
    private static final long DEFAULT_CACHE_TTL_MS = 3600000L;

    /**
     * The engine, for adding dialects in a subclass
     */
    protected final org.thymeleaf.TemplateEngine templateEngine;

    /**
     * Uses the templates in the directory "templates" of the class path with the extension ".html".
     */
    public ThymeleafTemplateEngine() {
        this(DEFAULT_PREFIX, DEFAULT_SUFFIX);
    }

    /**
     * Uses the templates of the class path with the specified prefix and suffix.
     *
     * @param prefix the prefix (template directory in resource path), null for the default
     * @param suffix the suffix (e.g. .html), null for the default
     */
    public ThymeleafTemplateEngine(String prefix, String suffix) {
        this(createDefaultTemplateResolver(prefix, suffix));
    }

    /**
     * Uses the templates that the resolver finds.
     *
     * @param templateResolver the template resolver.
     */
    public ThymeleafTemplateEngine(ITemplateResolver templateResolver) {
        this(createTemplateEngine(templateResolver));
    }

    /**
     * Uses an engine that is already configured.
     *
     * @param templateEngine the engine
     */
    public ThymeleafTemplateEngine(org.thymeleaf.TemplateEngine templateEngine) {
        this.templateEngine = templateEngine;
    }

    /**
     * @param modelAndView the model and the name of the view
     * @return the locale for messages, numbers and dates. The default locale of the JVM unless it is overridden.
     */
    protected Locale locale(ModelAndView modelAndView) {
        return Locale.getDefault();
    }

    @Override
    protected void render(ModelAndView modelAndView, TemplateOutput output) {
        if (!(modelAndView.getModel() instanceof Map<?, ?> model)) {
            throw new IllegalArgumentException("modelAndView.getModel() must return a java.util.Map");
        }
        Context context = new Context(locale(modelAndView));
        model.forEach((name, value) -> context.setVariable((String) name, value));
        templateEngine.process(modelAndView.getViewName(), context, output);
    }

    private static org.thymeleaf.TemplateEngine createTemplateEngine(ITemplateResolver templateResolver) {
        org.thymeleaf.TemplateEngine templateEngine = new org.thymeleaf.TemplateEngine();
        templateEngine.setTemplateResolver(templateResolver);
        return templateEngine;
    }

    private static ITemplateResolver createDefaultTemplateResolver(String prefix, String suffix) {
        ClassLoaderTemplateResolver templateResolver = new ClassLoaderTemplateResolver();
        templateResolver.setTemplateMode(TemplateMode.HTML);
        templateResolver.setCharacterEncoding(StandardCharsets.UTF_8.name());
        templateResolver.setPrefix(prefix != null ? prefix : DEFAULT_PREFIX);
        templateResolver.setSuffix(suffix != null ? suffix : DEFAULT_SUFFIX);
        templateResolver.setCacheTTLMs(DEFAULT_CACHE_TTL_MS);
        return templateResolver;
    }
}
