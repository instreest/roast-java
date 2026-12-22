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
package io.github.instreest.roast.servlet;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.util.EnumSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.DispatcherType;
import jakarta.websocket.OnMessage;
import jakarta.websocket.server.PathParam;
import jakarta.websocket.server.ServerEndpoint;

import org.eclipse.jetty.ee11.servlet.DefaultServlet;
import org.eclipse.jetty.ee11.servlet.FilterHolder;
import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.ee11.websocket.jakarta.server.config.JakartaWebSocketServletContainerInitializer;
import org.eclipse.jetty.ee11.websocket.servlet.WebSocketUpgradeFilter;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import io.github.instreest.roast.Roast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Web sockets of an external container: the container deploys the endpoint and handles the handshake after the
 * filters of the application, so after {@link ApplicationFilter}.
 */
public class ExternalContainerWebSocketTest {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private static Server server;
    private static int port;
    private static IllegalStateException webSocketFailure;

    @ServerEndpoint("/rooms/{room}")
    public static class RoomEndpoint {

        @OnMessage
        public String onMessage(String message, @PathParam("room") String room) {
            return room + ": " + message;
        }
    }

    public static class App implements WebApplication {

        @Override
        public void init() {
            webSocketFailure = assertThrows(IllegalStateException.class,
                                            () -> Roast.webSocket("/rooms/{room}", RoomEndpoint.class));
            Roast.get("/rooms/taken", (request, response) -> "route");
        }
    }

    @BeforeClass
    public static void setup() throws Exception {
        server = new Server(0);
        ServletContextHandler context = new ServletContextHandler("/app");

        FilterHolder roast = new FilterHolder(ApplicationFilter.class);
        roast.setInitParameter(ApplicationFilter.APPLICATION_CLASS_PARAM, App.class.getName());
        context.addFilter(roast, "/*", EnumSet.of(DispatcherType.REQUEST));

        FilterHolder upgrade = new FilterHolder(WebSocketUpgradeFilter.class);
        upgrade.setName(WebSocketUpgradeFilter.class.getName());
        context.addFilter(upgrade, "/*", EnumSet.of(DispatcherType.REQUEST));
        JakartaWebSocketServletContainerInitializer.configure(
            context, (servletContext, container) -> container.addEndpoint(RoomEndpoint.class));

        context.addServlet(DefaultServlet.class, "/");
        server.setHandler(context);
        server.start();
        port = ((ServerConnector) server.getConnectors()[0]).getLocalPort();
    }

    @AfterClass
    public static void tearDown() throws Exception {
        server.stop();
    }

    private static CompletableFuture<WebSocket> connect(String path, CompletableFuture<String> answer) {
        return CLIENT.newWebSocketBuilder().buildAsync(URI.create("ws://localhost:" + port + path), new WebSocket.Listener() {
            @Override
            public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                answer.complete(data.toString());
                return null;
            }
        });
    }

    private static int rejectedWith(String path) {
        ExecutionException failure = assertThrows(
            ExecutionException.class, () -> connect(path, new CompletableFuture<>()).get(5, TimeUnit.SECONDS));
        assertTrue(String.valueOf(failure.getCause()), failure.getCause() instanceof WebSocketHandshakeException);
        return ((WebSocketHandshakeException) failure.getCause()).getResponse().statusCode();
    }

    @Test
    public void handshakeReachesTheContainer() throws Exception {
        CompletableFuture<String> answer = new CompletableFuture<>();
        WebSocket webSocket = connect("/app/rooms/lobby", answer).get(5, TimeUnit.SECONDS);
        try {
            webSocket.sendText("hi", true);
            assertEquals("lobby: hi", answer.get(5, TimeUnit.SECONDS));
        } finally {
            webSocket.abort();
        }
    }

    @Test
    public void routeIsTriedBeforeTheWebSocket() {
        assertEquals(200, rejectedWith("/app/rooms/taken"));
    }

    @Test
    public void handshakeForAnUnknownPath_isAnsweredWith404() {
        assertEquals(404, rejectedWith("/app/unknown"));
    }

    @Test
    public void ordinaryRequestWithoutARoute_isStillAnsweredByRoast() throws Exception {
        HttpResponse<String> response = CLIENT.send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/app/rooms/lobby")).build(),
            HttpResponse.BodyHandlers.ofString());

        assertEquals(404, response.statusCode());
        assertEquals("<html><body><h2>404 Not found</h2></body></html>", response.body());
    }

    @Test
    public void webSocketOfRoast_pointsToTheContainer() {
        assertTrue(webSocketFailure.getMessage(), webSocketFailure.getMessage().contains("@ServerEndpoint"));
    }
}
