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

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * A template engine that writes the page instead of returning it as a String. This saves memory and time, see
 * {@link TemplateOutput}. Used the same way as any other {@link TemplateEngine}.
 */
public abstract class BufferedTemplateEngine extends TemplateEngine {

    /**
     * Renders the page.
     *
     * @param modelAndView the model and the name of the view
     * @param output       where to write the page
     * @throws IOException if the template can not be read
     */
    protected abstract void render(ModelAndView modelAndView, TemplateOutput output) throws IOException;

    /**
     * Renders the page to a String, for use outside of a template route.
     * Final because template routes do not call it: override {@link #render(ModelAndView, TemplateOutput)}.
     */
    @Override
    public final String render(ModelAndView modelAndView) {
        return renderToOutput(modelAndView).toString();
    }

    final TemplateOutput renderToOutput(ModelAndView modelAndView) {
        TemplateOutput output = new TemplateOutput();
        try {
            render(modelAndView, output);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return output;
    }
}
