Web sockets
===========

`webSocket(path, handler)` accepts handlers of two APIs. roast-java recognises the API from the class. Use Jakarta
WebSocket for new handlers: it is the standard, so a handler is not tied to the server. The Jetty WebSocket API remains
available for existing handlers.

| | Jakarta WebSocket | Jetty WebSocket API |
|---|---|---|
| Handler | `@ServerEndpoint` class or subclass of `jakarta.websocket.Endpoint` | `@WebSocket` class or `Session.Listener` |
| Tied to Jetty | no, it is the standard of Jakarta EE | yes |
| Dependency | `jetty-ee11-websocket-jakarta-server`, to be added by the application | included |
| Instances | a class gets an instance per connection | one instance for all connections |
| Path | can have parameters, `/rooms/{room}` | fixed |

Web sockets are declared before the first route. Routes are tried first: a route that matches the path of a web
socket answers the request, and the connection is not upgraded.

`webSocket(...)` configures the embedded server only. In an external container web sockets belong to the container, see
[below](#external-container).

Jakarta WebSocket
-----------------

Add the Jakarta WebSocket container of Jetty, in the version of Jetty that roast-java uses:

```xml
<dependency>
    <groupId>org.eclipse.jetty.ee11.websocket</groupId>
    <artifactId>jetty-ee11-websocket-jakarta-server</artifactId>
    <version>12.1.16</version>
</dependency>
```

```java
@ServerEndpoint("/rooms/{room}")
public class RoomEndpoint {

    @OnMessage
    public String onMessage(String message, @PathParam("room") String room) {
        return room + ": " + message;   // the return value is sent back
    }
}

webSocket("/rooms/{room}", RoomEndpoint.class);
```

* The path of `@ServerEndpoint` has to be the path given to `webSocket`; the server does not start otherwise.
  A subclass of `Endpoint` has no path of its own and uses the path given to `webSocket`.
* `webSocket(path, EndpointClass.class)` creates an instance for every connection, as Jakarta WebSocket specifies.
  `webSocket(path, new EndpointClass())` uses that one instance for all connections: its fields are shared and have
  to be thread-safe.
* The encoders, decoders, subprotocols and the configurator of the annotation are used. An endpoint whose annotation
  names a configurator can only be registered as a class, because the configurator decides about the instances: the
  server does not start when an instance is given.
* Without the dependency the server does not start, and the exception names the dependency.

Jetty WebSocket API
-------------------

```java
@WebSocket
public class EchoHandler {

    @OnWebSocketMessage
    public void onMessage(Session session, String message) {
        session.sendText(message, Callback.NOOP);
    }
}

webSocket("/echo", EchoHandler.class);
```

Idle timeout
------------

`webSocketIdleTimeoutMillis(...)` applies to both APIs. For Jakarta WebSocket it becomes the default maximum idle
timeout of sessions (`ServerContainer.setDefaultMaxSessionIdleTimeout`).

External container
------------------

An external container that supports Jakarta WebSocket deploys the classes of the web application that are annotated
with `@ServerEndpoint` itself. They are not registered with `webSocket(...)`, which throws an exception there. A
subclass of `Endpoint` is deployed with a `jakarta.websocket.server.ServerApplicationConfig`.

`ApplicationFilter` passes a WebSocket handshake on to the container when no route matches its path. Whether a route or
a web socket with the same path has priority depends on the container, so give them different paths. Handlers of the
Jetty WebSocket API are not deployed by a container.
