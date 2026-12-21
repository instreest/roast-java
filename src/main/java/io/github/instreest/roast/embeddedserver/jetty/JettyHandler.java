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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Map;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.eclipse.jetty.ee11.servlet.FilterHolder;
import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.ee11.servlet.ServletHolder;
import org.eclipse.jetty.http.MimeTypes;

/**
 * Simple Jetty Handler
 * <p>
 * Since Jetty 12 the Servlet API is only available inside a servlet context, so this handler is a
 * {@link ServletContextHandler} (context path "/", sessions enabled) that runs the Roast filter for every request.
 * Requests that Roast does not consume are passed down the filter chain (e.g. to the WebSocket upgrade filter)
 * and finally answered with a 404.
 *
 * @author Per Wendel
 */
public class JettyHandler extends ServletContextHandler {

    private final Filter filter;

    private final ServletHolder notConsumedServlet;

    public JettyHandler(Filter filter) {
        super("/", ServletContextHandler.SESSIONS);
        this.filter = filter;

        // Text is UTF-8 unless the application says otherwise: request bodies and parameters without a charset are
        // read as UTF-8, and a writer obtained from the raw response writes UTF-8 (standard Servlet API).
        setDefaultRequestCharacterEncoding(StandardCharsets.UTF_8.name());
        setDefaultResponseCharacterEncoding(StandardCharsets.UTF_8.name());
        doNotInferCharsets();

        // The session cookie is not sent with requests that other sites make on behalf of the user (forms, images,
        // scripts), only when the user navigates to this site. Service.sessionCookie(...) changes it.
        getSessionCookieConfig().setAttribute("SameSite", "Lax");

        addFilter(new FilterHolder(new MatcherFilterBridge()), "/*", EnumSet.of(DispatcherType.REQUEST));
        // Mapped to "/*" so that, like before, the whole request path is exposed as path info.
        notConsumedServlet = new ServletHolder("not-consumed", new NotConsumedServlet());
        addServlet(notConsumedServlet, "/*");
    }

    /**
     * Allows multipart requests. The multipart configuration of Jakarta Servlet belongs to the servlet a request is
     * mapped to, which is the servlet at the end of the chain here; it also applies when a filter, and so a route,
     * reads the parts.
     *
     * @param multipartConfig where uploaded files are stored and how large they can be
     */
    public void setMultipartConfig(MultipartConfigElement multipartConfig) {
        notConsumedServlet.getRegistration().setMultipartConfig(multipartConfig);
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

    /**
     * Invokes the Roast filter and lets the rest of the chain handle the request if Roast did not consume it.
     */
    private final class MatcherFilterBridge implements Filter {

        @Override
        public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

            HttpRequestWrapper wrapper = new HttpRequestWrapper((HttpServletRequest) request);
            filter.doFilter(wrapper, response, null);

            if (wrapper.notConsumed()) {
                chain.doFilter(request, response);
            }
        }
    }

    /**
     * End of the chain: nothing (neither Roast nor any other filter) consumed the request.
     */
    private static final class NotConsumedServlet extends HttpServlet {
        private static final long serialVersionUID = 1L;

        @Override
        protected void service(HttpServletRequest request, HttpServletResponse response) throws IOException {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
        }
    }

}
