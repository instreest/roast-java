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
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast"; the HTTP method is found
 * without converting its name with the language of the JVM.
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.http.matching;

import java.io.IOException;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import io.github.instreest.roast.CustomErrorPages;
import io.github.instreest.roast.ExceptionMapper;
import io.github.instreest.roast.HaltException;
import io.github.instreest.roast.RequestResponseFactory;
import io.github.instreest.roast.Response;
import io.github.instreest.roast.route.HttpMethod;
import io.github.instreest.roast.serialization.SerializerChain;
import io.github.instreest.roast.staticfiles.StaticFilesConfiguration;
import io.github.instreest.roast.utils.RouteUtils;

/**
 * Matches Roast routes and filters.
 *
 * @author Per Wendel
 */
public class MatcherFilter implements Filter {

    /**
     * Request attribute that is set when the connection cannot be used for another request after the response.
     */
    public static final String CLOSE_CONNECTION_ATTRIBUTE = "io.github.instreest.roast.closeConnection";

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(MatcherFilter.class);

    private static final String ACCEPT_TYPE_REQUEST_MIME_HEADER = "Accept";
    private static final String HTTP_METHOD_OVERRIDE_HEADER = "X-HTTP-Method-Override";

    private final UnhandledExceptionPages unhandledExceptionPages;

    private final StaticFilesConfiguration staticFiles;

    private io.github.instreest.roast.route.Routes routeMatcher;
    private SerializerChain serializerChain;
    private ExceptionMapper exceptionMapper;

    private boolean externalContainer;
    private boolean hasOtherHandlers;

    /**
     * Constructor
     *
     * @param routeMatcher      The route matcher
     * @param staticFiles       The static files configuration object
     * @param externalContainer Tells the filter that Roast is run in an external web container.
     *                          If true, chain.doFilter will be invoked if request is not consumed by Roast.
     * @param hasOtherHandlers  If true, do nothing if request is not consumed by Roast in order to let others handlers process the request.
     */
    public MatcherFilter(io.github.instreest.roast.route.Routes routeMatcher,
                         StaticFilesConfiguration staticFiles,
                         ExceptionMapper exceptionMapper,
                         boolean externalContainer,
                         boolean hasOtherHandlers) {

        this.routeMatcher = routeMatcher;
        this.staticFiles = staticFiles;
        this.exceptionMapper = exceptionMapper;
        this.externalContainer = externalContainer;
        this.hasOtherHandlers = hasOtherHandlers;
        this.serializerChain = new SerializerChain();
        this.unhandledExceptionPages = UnhandledExceptionPages.load();
    }

    @Override
    public void init(FilterConfig config) {
        //
    }

    @Override
    public void doFilter(ServletRequest servletRequest,
                         ServletResponse servletResponse,
                         FilterChain chain) throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) servletRequest;
        HttpServletResponse httpResponse = (HttpServletResponse) servletResponse;

        // handle static resources
        boolean consumedByStaticFile = staticFiles.consume(httpRequest, httpResponse);

        if (consumedByStaticFile) {
            return;
        }

        HttpMethod httpMethod = HttpMethod.ofRequest(getHttpMethodFrom(httpRequest));

        // The path as it was sent, so that an encoded character of a path parameter is decoded once, but without
        // dot segments: filters and routes have to be matched against the path that getPathInfo() describes
        String uri = RouteUtils.removeDotSegments(httpRequest.getRequestURI());
        String acceptType = httpRequest.getHeader(ACCEPT_TYPE_REQUEST_MIME_HEADER);

        Body body = Body.create();

        RequestWrapper requestWrapper = RequestWrapper.create();
        ResponseWrapper responseWrapper = ResponseWrapper.create();

        Response response = RequestResponseFactory.create(httpResponse);

        RouteContext context = RouteContext.create()
                .withMatcher(routeMatcher)
                .withHttpRequest(httpRequest)
                .withUri(uri)
                .withAcceptType(acceptType)
                .withBody(body)
                .withRequestWrapper(requestWrapper)
                .withResponseWrapper(responseWrapper)
                .withResponse(response)
                .withHttpMethod(httpMethod);

        try {
            try {

                BeforeFilters.execute(context);
                Routes.execute(context);
                AfterFilters.execute(context);

            } catch (HaltException halt) {

                Halt.modify(httpResponse, body, halt);

            } catch (Exception generalException) {

                GeneralError.modify(
                        httpRequest,
                        httpResponse,
                        body,
                        requestWrapper,
                        responseWrapper,
                        exceptionMapper,
                        unhandledExceptionPages,
                        generalException);

            }

            // If redirected and content is null set to empty string to not throw NotConsumedException
            if (body.notSet() && responseWrapper.isRedirected()) {
                body.set("");
            }

            if (body.notSet() && hasOtherHandlers) {
                if (servletRequest instanceof HttpRequestWrapper) {
                    ((HttpRequestWrapper) servletRequest).notConsumed(true);
                    return;
                }
            }

            // The web sockets of an external container belong to the container. Depending on the container they are
            // handled after this filter, so a handshake that no route answers is passed on.
            if (body.notSet() && externalContainer && chain != null && isWebSocketHandshake(httpRequest)) {
                chain.doFilter(httpRequest, httpResponse);
                return;
            }

            if (body.notSet()) {
                LOG.info("The requested route [{}] has not been mapped in Roast for {}: [{}]",
                         uri, ACCEPT_TYPE_REQUEST_MIME_HEADER, acceptType);
                httpResponse.setStatus(HttpServletResponse.SC_NOT_FOUND);

                if (CustomErrorPages.existsFor(404)) {
                    requestWrapper.setDelegate(RequestResponseFactory.create(httpRequest));
                    responseWrapper.setDelegate(RequestResponseFactory.create(httpResponse));
                    body.set(CustomErrorPages.getFor(404, requestWrapper, responseWrapper));
                } else {
                    body.set(String.format(CustomErrorPages.NOT_FOUND));
                }
            }
        } finally {
            try {
                AfterAfterFilters.execute(context);
            } catch (Exception generalException) {
                GeneralError.modify(
                        httpRequest,
                        httpResponse,
                        body,
                        requestWrapper,
                        responseWrapper,
                        exceptionMapper,
                        unhandledExceptionPages,
                        generalException);
            }
        }

        if (body.isSet()) {
            announceClosedConnection(httpRequest, httpResponse);
            body.serializeTo(httpResponse, serializerChain, httpRequest);
        } else if (chain != null) {
            chain.doFilter(httpRequest, httpResponse);
        }
    }

    /**
     * Tells the client that the connection is closed after the response. Otherwise a client that keeps connections
     * alive may send its next request over it and lose that request.
     */
    private static void announceClosedConnection(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        // HTTP/2 has no such header
        if (httpRequest.getAttribute(CLOSE_CONNECTION_ATTRIBUTE) != null
            && httpRequest.getProtocol().startsWith("HTTP/1.")) {
            httpResponse.setHeader("Connection", "close");
        }
    }

    private static boolean isWebSocketHandshake(HttpServletRequest httpRequest) {
        return "GET".equals(httpRequest.getMethod()) && "websocket".equalsIgnoreCase(httpRequest.getHeader("Upgrade"));
    }

    private String getHttpMethodFrom(HttpServletRequest httpRequest) {
        String method = httpRequest.getHeader(HTTP_METHOD_OVERRIDE_HEADER);

        if (method == null) {
            method = httpRequest.getMethod();
        }
        return method;
    }

    @Override
    public void destroy() {
    }


}
