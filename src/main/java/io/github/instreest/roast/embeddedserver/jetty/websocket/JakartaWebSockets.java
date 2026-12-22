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
package io.github.instreest.roast.embeddedserver.jetty.websocket;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.ee11.websocket.jakarta.server.config.JakartaWebSocketServletContainerInitializer;

import jakarta.websocket.server.ServerEndpoint;
import jakarta.websocket.server.ServerEndpointConfig;

/**
 * Registers endpoints of Jakarta WebSocket ({@code @ServerEndpoint} classes and {@code Endpoint} subclasses) with
 * the Jakarta WebSocket container of Jetty. Only loaded when such an endpoint is registered and the container is on
 * the class path: Jakarta WebSocket and its Jetty implementation are optional dependencies.
 */
final class JakartaWebSockets {

    private JakartaWebSockets() {
    }

    static void configure(ServletContextHandler servletContextHandler,
                          Map<String, WebSocketHandlerWrapper> endpoints,
                          Optional<Long> idleTimeoutMillis) {
        // Resolve the configurations up front so that problems are reported here and not on start
        List<ServerEndpointConfig> configs = new ArrayList<>();
        endpoints.forEach((path, endpoint) -> configs.add(Configs.create(path, endpoint)));

        JakartaWebSocketServletContainerInitializer.configure(servletContextHandler, (servletContext, container) -> {
            idleTimeoutMillis.ifPresent(container::setDefaultMaxSessionIdleTimeout);
            for (ServerEndpointConfig config : configs) {
                container.addEndpoint(config);
            }
        });
    }

    /**
     * Builds the configuration of an endpoint.
     */
    private static final class Configs {

        private Configs() {
        }

        static ServerEndpointConfig create(String path, WebSocketHandlerWrapper endpoint) {
            Class<?> endpointClass = endpoint.getHandlerClass();
            ServerEndpointConfig.Builder builder = ServerEndpointConfig.Builder.create(endpointClass, path);

            ServerEndpoint annotation = endpointClass.getAnnotation(ServerEndpoint.class);
            if (annotation != null) {
                if (!annotation.value().equals(path)) {
                    throw new IllegalArgumentException(
                        "The WebSocket endpoint " + endpointClass.getName() + " is annotated with the path '"
                            + annotation.value() + "' but is registered for '" + path + "'. Use the same path.");
                }
                builder.decoders(List.of(annotation.decoders()))
                    .encoders(List.of(annotation.encoders()))
                    .subprotocols(List.of(annotation.subprotocols()));
            }

            // Jetty takes the configurator from the annotation if it names one, and ignores the one set here
            if (endpoint.isInstance()) {
                if (annotation != null && annotation.configurator() != ServerEndpointConfig.Configurator.class) {
                    throw new IllegalArgumentException(
                        "The WebSocket endpoint " + endpointClass.getName() + " names the configurator "
                            + annotation.configurator().getName() + ", which decides about the instances of the "
                            + "endpoint: register the class instead of an instance, or remove the configurator.");
                }
                // Jakarta WebSocket creates an endpoint per connection: hand out the instance of the application
                Object instance = endpoint.getHandler();
                builder.configurator(new ServerEndpointConfig.Configurator() {
                    @Override
                    public <T> T getEndpointInstance(Class<T> type) {
                        return type.cast(instance);
                    }
                });
            }
            return builder.build();
        }
    }
}
