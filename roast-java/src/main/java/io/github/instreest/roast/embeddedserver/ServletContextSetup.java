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
package io.github.instreest.roast.embeddedserver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterRegistration;
import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.ServletContainerInitializer;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRegistration;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import io.github.instreest.roast.http.matching.HttpRequestWrapper;

/**
 * Sets up the servlet context of an embedded server: the filter that runs the routes, the end of the filter chain,
 * the character encoding, the session cookie and multipart requests. Uses the Jakarta Servlet API only, so it does
 * not depend on the server; the server has to call it while the context is starting, as it does with every
 * {@link ServletContainerInitializer}.
 */
public final class ServletContextSetup implements ServletContainerInitializer {

    private static final String SAME_SITE = "SameSite";

    private final Filter filter;
    private MultipartConfigElement multipartConfig;

    /**
     * @param filter the filter that runs the routes
     */
    public ServletContextSetup(Filter filter) {
        this.filter = filter;
    }

    /**
     * Allows multipart requests. Has to be called before the context is started.
     *
     * @param multipartConfig where uploaded files are stored and how large they can be
     */
    public void setMultipartConfig(MultipartConfigElement multipartConfig) {
        this.multipartConfig = multipartConfig;
    }

    @Override
    public void onStartup(Set<Class<?>> classes, ServletContext context) {
        // Text is UTF-8 unless the application says otherwise: request bodies and parameters without a charset are
        // read as UTF-8, and a writer obtained from the raw response writes UTF-8.
        context.setRequestCharacterEncoding(StandardCharsets.UTF_8.name());
        context.setResponseCharacterEncoding(StandardCharsets.UTF_8.name());

        // The session cookie is not sent with requests that other sites make on behalf of the user (forms, images,
        // scripts), only when the user navigates to this site. Service.sessionCookie(...) changes it.
        SessionCookieConfig sessionCookie = context.getSessionCookieConfig();
        if (sessionCookie.getAttribute(SAME_SITE) == null) {
            sessionCookie.setAttribute(SAME_SITE, "Lax");
        }

        FilterRegistration.Dynamic routes = context.addFilter("roast", new MatcherFilterBridge(filter));
        routes.setAsyncSupported(true);
        // In front of all other filters (isMatchAfter = false): web sockets are tried after the routes
        routes.addMappingForUrlPatterns(EnumSet.of(DispatcherType.REQUEST), false, "/*");

        // Mapped to "/*" so that the whole request path is exposed as path info. The multipart configuration belongs
        // to the servlet a request is mapped to; it also applies when a filter, and so a route, reads the parts.
        ServletRegistration.Dynamic notConsumed = context.addServlet("not-consumed", new NotConsumedServlet());
        notConsumed.setAsyncSupported(true);
        notConsumed.addMapping("/*");
        if (multipartConfig != null) {
            notConsumed.setMultipartConfig(multipartConfig);
        }
    }

    /**
     * Invokes the Roast filter and lets the rest of the chain handle the request if Roast did not consume it.
     */
    private record MatcherFilterBridge(Filter filter) implements Filter {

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
