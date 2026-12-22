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
package io.github.instreest.roast;

import static io.github.instreest.roast.Service.ignite;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.websocket.api.Callback;
import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.api.annotations.OnWebSocketClose;
import org.eclipse.jetty.websocket.api.annotations.OnWebSocketMessage;
import org.eclipse.jetty.websocket.api.annotations.WebSocket;
import org.eclipse.jetty.websocket.client.WebSocketClient;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import io.github.instreest.roast.embeddedserver.jetty.websocket.WebSocketHandlerClassWrapper;
import io.github.instreest.roast.embeddedserver.jetty.websocket.WebSocketHandlerInstanceWrapper;
import io.github.instreest.roast.embeddedserver.jetty.websocket.WebSocketHandlerWrapper;
import io.github.instreest.roast.embeddedserver.jetty.websocket.WebSocketServletContextHandlerFactory;
import io.github.instreest.roast.embeddedserver.jetty.websocket.WebSocketTestHandler;

import jakarta.websocket.Endpoint;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.MessageHandler;
import jakarta.websocket.HandshakeResponse;
import jakarta.websocket.OnMessage;
import jakarta.websocket.server.HandshakeRequest;
import jakarta.websocket.server.PathParam;
import jakarta.websocket.server.ServerEndpoint;
import jakarta.websocket.server.ServerEndpointConfig;

/**
 * Endpoints of Jakarta WebSocket, registered with the same webSocket(...) methods as handlers of the Jetty API.
 */
public class JakartaWebSocketTest {

    @ServerEndpoint("/rooms/{room}")
    public static class RoomEndpoint {

        static final AtomicInteger INSTANCES = new AtomicInteger();

        public RoomEndpoint() {
            INSTANCES.incrementAndGet();
        }

        @OnMessage
        public String onMessage(String message, @PathParam("room") String room) {
            return room + ": " + message;
        }
    }

    @ServerEndpoint("/counter")
    public static class CountingEndpoint {

        private final AtomicInteger messages = new AtomicInteger();

        @OnMessage
        public String onMessage(String message) {
            return "message " + messages.incrementAndGet();
        }
    }

    public static class ProgrammaticEndpoint extends Endpoint {

        @Override
        public void onOpen(jakarta.websocket.Session session, EndpointConfig config) {
            session.addMessageHandler(String.class, (MessageHandler.Whole<String>) message ->
                session.getAsyncRemote().sendText("programmatic: " + message));
        }
    }

    @ServerEndpoint("/annotated-path")
    public static class OtherPathEndpoint {

        @OnMessage
        public String onMessage(String message) {
            return message;
        }
    }

    public static class CountingConfigurator extends ServerEndpointConfig.Configurator {

        static final AtomicInteger INSTANCES = new AtomicInteger();
        static final AtomicInteger HANDSHAKES = new AtomicInteger();

        public CountingConfigurator() {
            INSTANCES.incrementAndGet();
        }

        @Override
        public void modifyHandshake(ServerEndpointConfig config, HandshakeRequest request, HandshakeResponse response) {
            HANDSHAKES.incrementAndGet();
        }
    }

    @ServerEndpoint(value = "/configured", configurator = CountingConfigurator.class)
    public static class ConfiguredEndpoint {

        @OnMessage
        public String onMessage(String message) {
            return "configured: " + message;
        }
    }

    @WebSocket
    public static class Client {

        final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        final BlockingQueue<Integer> closes = new LinkedBlockingQueue<>();

        @OnWebSocketMessage
        public void onMessage(String message) {
            messages.add(message);
        }

        @OnWebSocketClose
        public void onClose(int statusCode, String reason) {
            closes.add(statusCode);
        }
    }

    private static Service service;
    private static Service shortIdle;
    private static WebSocketClient client;

    @BeforeClass
    public static void setup() throws Exception {
        service = ignite().port(0);
        service.webSocket("/rooms/{room}", RoomEndpoint.class);
        service.webSocket("/counter", new CountingEndpoint());
        service.webSocket("/programmatic", ProgrammaticEndpoint.class);
        service.webSocket("/configured", ConfiguredEndpoint.class);
        service.webSocket("/jetty", WebSocketTestHandler.class);
        service.webSocket("/taken", ProgrammaticEndpoint.class);
        service.get("/taken", (request, response) -> "route");
        service.get("/hello", (request, response) -> "Hello");
        service.awaitInitialization();

        shortIdle = ignite().port(0).webSocketIdleTimeoutMillis(300);
        shortIdle.webSocket("/programmatic", ProgrammaticEndpoint.class);
        shortIdle.get("/hello", (request, response) -> "Hello");
        shortIdle.awaitInitialization();

        client = new WebSocketClient();
        client.start();
    }

    @AfterClass
    public static void tearDown() throws Exception {
        client.stop();
        service.stop();
        shortIdle.stop();
        service.awaitStop();
        shortIdle.awaitStop();
    }

    private static Session connect(Service target, String path, Client handler) throws Exception {
        return client.connect(handler, URI.create("ws://localhost:" + target.port() + path)).get(5, TimeUnit.SECONDS);
    }

    private static String exchange(String path, String message) throws Exception {
        Client handler = new Client();
        Session session = connect(service, path, handler);
        try {
            session.sendText(message, Callback.NOOP);
            return handler.messages.poll(5, TimeUnit.SECONDS);
        } finally {
            session.close();
        }
    }

    @Test
    public void annotatedEndpoint_withAPathParameter() throws Exception {
        assertEquals("lobby: hi", exchange("/rooms/lobby", "hi"));
        assertEquals("kitchen: hi", exchange("/rooms/kitchen", "hi"));
    }

    @Test
    public void endpointClass_getsAnInstancePerConnection() throws Exception {
        int before = RoomEndpoint.INSTANCES.get();

        exchange("/rooms/a", "1");
        exchange("/rooms/a", "2");

        assertEquals(before + 2, RoomEndpoint.INSTANCES.get());
    }

    @Test
    public void endpointInstance_isSharedByAllConnections() throws Exception {
        String first = exchange("/counter", "x");
        String second = exchange("/counter", "x");

        assertNotNull(first);
        int firstNumber = Integer.parseInt(first.substring("message ".length()));
        assertEquals("message " + (firstNumber + 1), second);
    }

    @Test
    public void programmaticEndpoint() throws Exception {
        assertEquals("programmatic: ping", exchange("/programmatic", "ping"));
    }

    @Test
    public void handlersOfTheJettyApi_workNextToJakartaEndpoints() throws Exception {
        Client handler = new Client();
        Session session = connect(service, "/jetty", handler);
        session.sendText("to the Jetty handler", Callback.NOOP);
        session.close();

        assertNotNull(handler.closes.poll(5, TimeUnit.SECONDS));
        assertTrue(WebSocketTestHandler.events.toString(),
                   WebSocketTestHandler.events.contains("onMessage: to the Jetty handler"));
    }

    @Test
    public void routesAreTriedBeforeEndpoints() {
        // The route answers the upgrade request with 200, so the connection is not upgraded
        ExecutionException failure = assertThrows(ExecutionException.class,
                                                  () -> connect(service, "/taken", new Client()));
        assertTrue(failure.toString(), failure.getCause().getMessage().contains("200"));
    }

    @Test
    public void idleTimeout_appliesToJakartaEndpoints() throws Exception {
        Client handler = new Client();
        connect(shortIdle, "/programmatic", handler);

        assertNotNull("the idle connection should have been closed by the server",
                      handler.closes.poll(5, TimeUnit.SECONDS));
    }

    @Test
    public void pathOfTheAnnotation_hasToBeThePathTheEndpointIsRegisteredFor() {
        Map<String, WebSocketHandlerWrapper> handlers = new LinkedHashMap<>();
        handlers.put("/registered-path", new WebSocketHandlerClassWrapper(OtherPathEndpoint.class));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () ->
            WebSocketServletContextHandlerFactory.configure(new ServletContextHandler("/"), handlers, Optional.empty()));

        assertTrue(failure.getMessage(), failure.getMessage().contains("/annotated-path"));
        assertTrue(failure.getMessage(), failure.getMessage().contains("/registered-path"));
    }

    @Test
    public void configuratorOfTheAnnotation_isUsedForAnEndpointClass() throws Exception {
        int before = CountingConfigurator.HANDSHAKES.get();

        assertEquals("configured: hi", exchange("/configured", "hi"));

        assertEquals(before + 1, CountingConfigurator.HANDSHAKES.get());
        assertEquals(1, CountingConfigurator.INSTANCES.get());
    }

    @Test
    public void endpointInstance_cannotBeCombinedWithAConfigurator() {
        Map<String, WebSocketHandlerWrapper> handlers = new LinkedHashMap<>();
        handlers.put("/configured", new WebSocketHandlerInstanceWrapper(new ConfiguredEndpoint()));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () ->
            WebSocketServletContextHandlerFactory.configure(new ServletContextHandler("/"), handlers, Optional.empty()));

        assertTrue(failure.getMessage(), failure.getMessage().contains(CountingConfigurator.class.getName()));
    }

    @Test
    public void kindOfHandler_isRecognisedFromTheClass() {
        assertTrue(WebSocketHandlerWrapper.isJakartaEndpoint(RoomEndpoint.class));
        assertTrue(WebSocketHandlerWrapper.isJakartaEndpoint(ProgrammaticEndpoint.class));
        assertTrue(!WebSocketHandlerWrapper.isJakartaEndpoint(WebSocketTestHandler.class));
        assertThrows(IllegalArgumentException.class, () -> new WebSocketHandlerClassWrapper(String.class));
    }
}
