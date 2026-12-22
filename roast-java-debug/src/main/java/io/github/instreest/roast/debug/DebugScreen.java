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
package io.github.instreest.roast.debug;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.instreest.roast.Request;
import io.github.instreest.roast.UnhandledExceptionPage;

/**
 * Shows the exception, the source and the request in the browser when a route or filter fails during development.
 * <p>
 * Enabled when an IDE has started the application to debug it. The system property {@code roast.debug} enables
 * ({@code true}) or disables ({@code false}) it in any case. Only browsers on the same computer get to see it.
 */
public final class DebugScreen implements UnhandledExceptionPage {

    private static final Logger LOG = LoggerFactory.getLogger(DebugScreen.class);

    private final boolean enabled = DebugMode.isEnabled();

    /**
     * Used by the {@link java.util.ServiceLoader}.
     */
    public DebugScreen() {
        if (enabled) {
            LOG.warn("The debug screen is enabled: exceptions are shown to browsers on this computer. "
                         + "-D{}=false disables it.", DebugMode.PROPERTY);
        }
    }

    @Override
    public String render(Exception exception, Request request) {
        if (!enabled || !acceptsHtml(request) || !LocalRequests.isLocal(request.raw())) {
            return null;
        }
        return new DebugPage(new SourceFinder()).render(exception, request);
    }

    /**
     * Browsers ask for HTML. Other clients, such as tests or scripts of a page, get the ordinary response.
     */
    private static boolean acceptsHtml(Request request) {
        String accept = request.headers("Accept");
        return accept != null && accept.contains("text/html");
    }
}
