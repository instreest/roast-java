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
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver.jetty.websocket;

import java.time.Duration;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import jakarta.servlet.DispatcherType;

import org.eclipse.jetty.ee11.servlet.FilterHolder;
import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.ee11.websocket.jakarta.server.config.JakartaWebSocketServletContainerInitializer;
import org.eclipse.jetty.ee11.websocket.server.JettyWebSocketCreator;
import org.eclipse.jetty.ee11.websocket.server.config.JettyWebSocketServletContainerInitializer;
import org.eclipse.jetty.ee11.websocket.servlet.WebSocketUpgradeFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.instreest.roast.embeddedserver.websocket.JakartaWebSocketEndpoints;
import io.github.instreest.roast.embeddedserver.websocket.WebSocketHandlerWrapper;

/**
 * Creates websocket servlet context handlers.
 */
public class WebSocketServletContextHandlerFactory {

    private static final Logger logger = LoggerFactory.getLogger(WebSocketServletContextHandlerFactory.class);
    private static final String JAKARTA_WEBSOCKET_CONTAINER =
        "org.eclipse.jetty.ee11.websocket.jakarta.server.config.JakartaWebSocketServletContainerInitializer";

    /**
     * Creates a new websocket servlet context handler.
     *
     * @param webSocketHandlers          webSocketHandlers
     * @param webSocketIdleTimeoutMillis webSocketIdleTimeoutMillis
     * @return a new websocket servlet context handler or 'null' if creation failed.
     */
    public static ServletContextHandler create(Map<String, WebSocketHandlerWrapper> webSocketHandlers,
                                               Optional<Long> webSocketIdleTimeoutMillis) {
        ServletContextHandler webSocketServletContextHandler = null;
        if (webSocketHandlers != null) {
            try {
                webSocketServletContextHandler = new ServletContextHandler("/", ServletContextHandler.SESSIONS);
                if (!configure(webSocketServletContextHandler, webSocketHandlers, webSocketIdleTimeoutMillis)) {
                    webSocketServletContextHandler = null;
                }
            } catch (Exception ex) {
                logger.error("creation of websocket context handler failed.", ex);
                webSocketServletContextHandler = null;
            }
        }
        return webSocketServletContextHandler;
    }

    /**
     * Configures web sockets on an existing (not yet started) servlet context handler. The WebSocket upgrade filter
     * is appended to the filters that are already registered on the context.
     *
     * @param servletContextHandler      the servlet context handler to add the web sockets to
     * @param webSocketHandlers          webSocketHandlers
     * @param webSocketIdleTimeoutMillis webSocketIdleTimeoutMillis
     * @return true if the web sockets were configured, false if there was nothing to configure or it failed.
     */
    public static boolean configure(ServletContextHandler servletContextHandler,
                                    Map<String, WebSocketHandlerWrapper> webSocketHandlers,
                                    Optional<Long> webSocketIdleTimeoutMillis) {
        if (servletContextHandler == null || webSocketHandlers == null) {
            return false;
        }
        Map<String, WebSocketHandlerWrapper> jakartaEndpoints = new LinkedHashMap<>();
        try {
            // Resolve the creators up front so that configuration problems are reported here and not on start.
            Map<String, JettyWebSocketCreator> creators = new LinkedHashMap<>();
            for (Map.Entry<String, WebSocketHandlerWrapper> entry : webSocketHandlers.entrySet()) {
                if (entry.getValue().isJakartaEndpoint()) {
                    jakartaEndpoints.put(entry.getKey(), entry.getValue());
                } else {
                    creators.put(entry.getKey(), WebSocketCreatorFactory.create(entry.getValue()));
                }
            }
            Optional<Long> idleTimeoutMillis = webSocketIdleTimeoutMillis == null ? Optional.empty()
                                                                                  : webSocketIdleTimeoutMillis;

            // Register the upgrade filter explicitly: Jetty would otherwise put it in front of all other filters.
            // It is found by Jetty through its name, and it is shared by both WebSocket APIs.
            FilterHolder upgradeFilter = new FilterHolder(WebSocketUpgradeFilter.class);
            upgradeFilter.setName(WebSocketUpgradeFilter.class.getName());
            upgradeFilter.setAsyncSupported(true);
            servletContextHandler.addFilter(upgradeFilter, "/*", EnumSet.of(DispatcherType.REQUEST));

            if (!creators.isEmpty()) {
                JettyWebSocketServletContainerInitializer.configure(servletContextHandler, (servletContext, container) -> {
                    idleTimeoutMillis.ifPresent(millis -> container.setIdleTimeout(Duration.ofMillis(millis)));
                    creators.forEach(container::addMapping);
                });
            }
        } catch (Exception ex) {
            logger.error("configuration of websocket context handler failed.", ex);
            return false;
        }
        if (!jakartaEndpoints.isEmpty()) {
            // A problem here (dependency missing, paths that differ) is an error of the application: it is thrown
            configureJakartaEndpoints(servletContextHandler, jakartaEndpoints, webSocketIdleTimeoutMillis);
        }
        return true;
    }

    private static void configureJakartaEndpoints(ServletContextHandler servletContextHandler,
                                                  Map<String, WebSocketHandlerWrapper> endpoints,
                                                  Optional<Long> webSocketIdleTimeoutMillis) {
        // Jakarta WebSocket is an optional dependency: check before the class that uses it is loaded
        try {
            Class.forName(JAKARTA_WEBSOCKET_CONTAINER, false, WebSocketServletContextHandlerFactory.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            throw new IllegalStateException(
                "A Jakarta WebSocket endpoint was registered, but the Jakarta WebSocket container of Jetty is not on "
                    + "the class path. Add the dependency org.eclipse.jetty.ee11.websocket:"
                    + "jetty-ee11-websocket-jakarta-server (same version as the other Jetty modules).", e);
        }
        JakartaWebSockets.configure(servletContextHandler, endpoints,
                                    webSocketIdleTimeoutMillis == null ? Optional.empty() : webSocketIdleTimeoutMillis);
    }

    /**
     * Starts the Jakarta WebSocket container of Jetty, the rest is done with the standard API. A class of its own,
     * so that it is only loaded when the container is on the class path.
     */
    private static final class JakartaWebSockets {

        static void configure(ServletContextHandler servletContextHandler,
                              Map<String, WebSocketHandlerWrapper> endpoints,
                              Optional<Long> idleTimeoutMillis) {
            JakartaWebSocketEndpoints jakartaEndpoints = new JakartaWebSocketEndpoints(endpoints, idleTimeoutMillis);
            JakartaWebSocketServletContainerInitializer.configure(
                servletContextHandler, (servletContext, container) -> jakartaEndpoints.register(container));
        }
    }

}
