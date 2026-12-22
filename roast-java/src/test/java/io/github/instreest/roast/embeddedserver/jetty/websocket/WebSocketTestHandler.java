/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver.jetty.websocket;

import static java.util.Collections.synchronizedList;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.api.annotations.OnWebSocketClose;
import org.eclipse.jetty.websocket.api.annotations.OnWebSocketOpen;
import org.eclipse.jetty.websocket.api.annotations.OnWebSocketMessage;
import org.eclipse.jetty.websocket.api.annotations.WebSocket;

@WebSocket
public class WebSocketTestHandler {
    public static final List<String> events = synchronizedList(new ArrayList<>());

    @OnWebSocketOpen
    public void connected(Session session) {
	events.add("onConnect");
    }

    @OnWebSocketClose
    public void closed(int statusCode, String reason) {
	events.add(String.format("onClose: %s %s", statusCode, reason));
    }

    @OnWebSocketMessage
    public void message(String message) {
	events.add("onMessage: " + message);
    }

}
