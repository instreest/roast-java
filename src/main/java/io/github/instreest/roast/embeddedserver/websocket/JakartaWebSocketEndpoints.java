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
package io.github.instreest.roast.embeddedserver.websocket;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.websocket.DeploymentException;
import jakarta.websocket.server.ServerContainer;
import jakarta.websocket.server.ServerEndpoint;
import jakarta.websocket.server.ServerEndpointConfig;

/**
 * Registers endpoints of Jakarta WebSocket ({@code @ServerEndpoint} classes and {@code Endpoint} subclasses) with
 * the {@link ServerContainer} of a server. Uses the standard API only, so it works with any implementation; the
 * server has to provide the container. Only to be loaded when such an endpoint is registered: Jakarta WebSocket is
 * an optional dependency.
 */
public final class JakartaWebSocketEndpoints {

    private final List<ServerEndpointConfig> configs = new ArrayList<>();
    private final Optional<Long> idleTimeoutMillis;

    /**
     * Resolves the configurations of the endpoints, so that problems are reported here and not on start.
     *
     * @param endpoints         the endpoints by path
     * @param idleTimeoutMillis the maximum idle timeout of the sessions, empty to keep the default of the container
     * @throws IllegalArgumentException if an endpoint cannot be registered for its path
     */
    public JakartaWebSocketEndpoints(Map<String, WebSocketHandlerWrapper> endpoints, Optional<Long> idleTimeoutMillis) {
        endpoints.forEach((path, endpoint) -> configs.add(createConfig(path, endpoint)));
        this.idleTimeoutMillis = idleTimeoutMillis;
    }

    /**
     * Registers the endpoints.
     *
     * @param container the container of the server, which Jakarta WebSocket publishes as the servlet context
     *                  attribute {@code jakarta.websocket.server.ServerContainer}
     * @throws DeploymentException if the container does not accept an endpoint
     */
    public void register(ServerContainer container) throws DeploymentException {
        idleTimeoutMillis.ifPresent(container::setDefaultMaxSessionIdleTimeout);
        for (ServerEndpointConfig config : configs) {
            container.addEndpoint(config);
        }
    }

    private static ServerEndpointConfig createConfig(String path, WebSocketHandlerWrapper endpoint) {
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

        // The configurator of the annotation has priority: Jetty ignores the one set here if there is one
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
