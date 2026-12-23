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
package io.github.instreest.roast.http.matching;

import java.util.ArrayList;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.instreest.roast.Request;
import io.github.instreest.roast.UnhandledExceptionPage;

/**
 * The implementations of {@link UnhandledExceptionPage} on the class path. A failure of one of them is logged and does
 * not affect the server.
 */
final class UnhandledExceptionPages {

    private static final Logger LOG = LoggerFactory.getLogger(UnhandledExceptionPages.class);

    private final List<UnhandledExceptionPage> pages;

    UnhandledExceptionPages(List<UnhandledExceptionPage> pages) {
        this.pages = List.copyOf(pages);
    }

    static UnhandledExceptionPages load() {
        List<UnhandledExceptionPage> pages = new ArrayList<>();
        try {
            ServiceLoader.load(UnhandledExceptionPage.class, UnhandledExceptionPage.class.getClassLoader())
                .forEach(pages::add);
        } catch (ServiceConfigurationError e) {
            LOG.warn("an implementation of UnhandledExceptionPage could not be loaded", e);
        }
        return new UnhandledExceptionPages(pages);
    }

    /**
     * @return the page of the first implementation that renders one, null if there is none
     */
    String render(Exception exception, Request request) {
        for (UnhandledExceptionPage page : pages) {
            try {
                String html = page.render(exception, request);
                if (html != null) {
                    return html;
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("{} could not render the page", page.getClass().getName(), e);
            }
        }
        return null;
    }
}
