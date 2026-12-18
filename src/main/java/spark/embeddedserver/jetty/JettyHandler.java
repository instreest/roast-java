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
 * by the roast-web fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25. The original copyright and license notices are retained.
 */
package spark.embeddedserver.jetty;

import java.io.IOException;
import java.util.EnumSet;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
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
 * {@link ServletContextHandler} (context path "/", sessions enabled) that runs the Spark filter for every request.
 * Requests that Spark does not consume are passed down the filter chain (e.g. to the WebSocket upgrade filter)
 * and finally answered with a 404.
 *
 * @author Per Wendel
 */
public class JettyHandler extends ServletContextHandler {

    private final Filter filter;

    public JettyHandler(Filter filter) {
        super("/", ServletContextHandler.SESSIONS);
        this.filter = filter;

        // Spark matches routes against the raw request URI, so URIs with encoded separators (e.g. %2F) that are
        // let through by the connector must not be rejected by the servlet layer.
        getServletHandler().setDecodeAmbiguousURIs(true);

        // Spark writes the response body itself: the content type set by the application is sent as it is, no
        // charset is to be inferred from it by Jetty (e.g. "text/plain" would become "text/plain;charset=iso-8859-1").
        getMimeTypes().setFrom(new NoInferredCharsetMimeTypes());

        addFilter(new FilterHolder(new SparkFilterBridge()), "/*", EnumSet.of(DispatcherType.REQUEST));
        // Mapped to "/*" so that, like before, the whole request path is exposed as path info.
        addServlet(new ServletHolder("spark-not-consumed", new NotConsumedServlet()), "/*");
    }

    /**
     * @return the session cookie configuration of this handler
     */
    public SessionCookieConfig getSessionCookieConfig() {
        return getSessionHandler().getSessionCookieConfig();
    }

    /**
     * Invokes the Spark filter and lets the rest of the chain handle the request if Spark did not consume it.
     */
    private final class SparkFilterBridge implements Filter {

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
     * The Jetty default mime types, without the charsets Jetty adds to content types that do not specify one.
     */
    private static final class NoInferredCharsetMimeTypes extends MimeTypes.Mutable {

        NoInferredCharsetMimeTypes() {
            _inferredEncodings.clear();
        }
    }

    /**
     * End of the chain: nothing (neither Spark nor any other filter) consumed the request.
     */
    private static final class NotConsumedServlet extends HttpServlet {
        private static final long serialVersionUID = 1L;

        @Override
        protected void service(HttpServletRequest request, HttpServletResponse response) throws IOException {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
        }
    }

}
