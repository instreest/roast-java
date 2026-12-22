/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver.jetty.websocket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.ee11.websocket.server.JettyWebSocketServerContainer;
import org.eclipse.jetty.ee11.websocket.servlet.WebSocketUpgradeFilter;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.websocket.client.WebSocketClient;
import org.junit.After;
import org.junit.Test;
import io.github.instreest.roast.embeddedserver.websocket.WebSocketHandlerClassWrapper;
import io.github.instreest.roast.embeddedserver.websocket.WebSocketHandlerWrapper;

public class WebSocketServletContextHandlerFactoryTest {

    final String webSocketPath = "/websocket";

    private ServletContextHandler servletContextHandler;
    private Server server;

    @After
    public void tearDown() throws Exception {
        if (server != null) {
            server.stop();
        }
    }

    /**
     * Web sockets are configured when the context starts, so the handler is started on an ephemeral port.
     */
    private int start(ServletContextHandler handler) throws Exception {
        server = new Server();
        ServerConnector connector = new ServerConnector(server);
        connector.setHost("localhost");
        connector.setPort(0);
        server.addConnector(connector);
        server.setHandler(handler);
        server.start();
        return connector.getLocalPort();
    }

    private void assertWebSocketIsMapped(int port) throws Exception {
        WebSocketClient client = new WebSocketClient();
        client.start();
        try {
            WebSocketTestClient ws = new WebSocketTestClient();
            client.connect(ws, URI.create("ws://localhost:" + port + webSocketPath)).get(10, TimeUnit.SECONDS);
            assertTrue("Should be able to talk to the WebSocket path specified when context handler was created",
                       ws.awaitClose(10, TimeUnit.SECONDS));
        } finally {
            client.stop();
        }
    }

    @Test
    public void testCreate_whenWebSocketHandlersIsNull_thenReturnNull() throws Exception {

        servletContextHandler = WebSocketServletContextHandlerFactory.create(null, Optional.empty());

        assertNull("Should return null because no WebSocket Handlers were passed", servletContextHandler);

    }

    @Test
    public void testCreate_whenNoIdleTimeoutIsPresent() throws Exception {

        Map<String, WebSocketHandlerWrapper> webSocketHandlers = new HashMap<>();

        webSocketHandlers.put(webSocketPath, new WebSocketHandlerClassWrapper(WebSocketTestHandler.class));

        servletContextHandler = WebSocketServletContextHandlerFactory.create(webSocketHandlers, Optional.empty());

        assertNotNull("Should return a context handler because WebSocket Handlers were passed", servletContextHandler);
        assertEquals("Should have a WebSocketUpgradeFilter because we configured it to have one",
                     1, servletContextHandler.getServletHandler().getFilters().length);
        assertEquals(WebSocketUpgradeFilter.class,
                     servletContextHandler.getServletHandler().getFilters()[0].getHeldClass());

        int port = start(servletContextHandler);

        assertNotNull("Should have a WebSocket container once started",
                      JettyWebSocketServerContainer.getContainer(servletContextHandler.getServletContext()));
        assertWebSocketIsMapped(port);
    }

    @Test
    public void testCreate_whenTimeoutIsPresent() throws Exception {

        final Long timeout = Long.valueOf(1000);

        Map<String, WebSocketHandlerWrapper> webSocketHandlers = new HashMap<>();

        webSocketHandlers.put(webSocketPath, new WebSocketHandlerClassWrapper(WebSocketTestHandler.class));

        servletContextHandler = WebSocketServletContextHandlerFactory.create(webSocketHandlers, Optional.of(timeout));

        assertNotNull("Should return a context handler because WebSocket Handlers were passed", servletContextHandler);

        int port = start(servletContextHandler);

        JettyWebSocketServerContainer container =
            JettyWebSocketServerContainer.getContainer(servletContextHandler.getServletContext());

        assertEquals("Timeout value should be the same as the timeout specified when context handler was created",
                     Duration.ofMillis(timeout), container.getIdleTimeout());
        assertWebSocketIsMapped(port);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testCreate_whenWebSocketContextHandlerCreationFails_thenThrowException() throws Exception {

        Map<String, WebSocketHandlerWrapper> webSocketHandlers = mock(Map.class);
        when(webSocketHandlers.entrySet()).thenThrow(new IllegalStateException(""));

        servletContextHandler = WebSocketServletContextHandlerFactory.create(webSocketHandlers, Optional.empty());

        assertNull("Should return null because Websocket context handler was not created", servletContextHandler);

    }
}
