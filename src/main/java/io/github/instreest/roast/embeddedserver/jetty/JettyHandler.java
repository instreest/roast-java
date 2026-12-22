/*
 * Copyright 2011- Per Wendel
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
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver.jetty;

import java.util.Map;

import jakarta.servlet.Filter;
import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.SessionCookieConfig;

import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.http.MimeTypes;

import io.github.instreest.roast.embeddedserver.ServletContextSetup;

/**
 * Simple Jetty Handler
 * <p>
 * Since Jetty 12 the Servlet API is only available inside a servlet context, so this handler is a
 * {@link ServletContextHandler} (context path "/", sessions enabled) that runs the Roast filter for every request.
 * Requests that Roast does not consume are passed down the filter chain (e.g. to the WebSocket upgrade filter)
 * and finally answered with a 404. The context is set up with the standard API by {@link ServletContextSetup}, only
 * what the standard does not cover is done here.
 *
 * @author Per Wendel
 */
public class JettyHandler extends ServletContextHandler {

    private final ServletContextSetup setup;

    public JettyHandler(Filter filter) {
        super("/", ServletContextHandler.SESSIONS);
        this.setup = new ServletContextSetup(filter);
        doNotInferCharsets();
        addServletContainerInitializer(setup);
    }

    /**
     * Allows multipart requests, see {@link ServletContextSetup#setMultipartConfig(MultipartConfigElement)}.
     *
     * @param multipartConfig where uploaded files are stored and how large they can be
     */
    public void setMultipartConfig(MultipartConfigElement multipartConfig) {
        setup.setMultipartConfig(multipartConfig);
    }

    /**
     * @return the session cookie configuration of this handler
     */
    public SessionCookieConfig getSessionCookieConfig() {
        return getSessionHandler().getSessionCookieConfig();
    }

    /**
     * Roast writes the response body itself, as bytes: the content type set by the application is to be sent as it
     * is. Jetty would otherwise infer a charset from some content types and add it, e.g. "text/plain" would become
     * "text/plain;charset=iso-8859-1" although the body is UTF-8. The default response encoding of the context
     * does not prevent this, the inference has priority. So the charsets Jetty infers are dropped; the mapping of
     * file extensions to mime types is kept.
     */
    private void doNotInferCharsets() {
        MimeTypes.Mutable mimeTypes = getMimeTypes();
        Map<String, String> mimeTypeByExtension = Map.copyOf(mimeTypes.getMimeMap());
        mimeTypes.clear();
        mimeTypeByExtension.forEach(mimeTypes::addMimeMapping);
    }

}
