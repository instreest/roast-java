/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver.jetty.websocket;

import java.lang.annotation.Annotation;

import org.eclipse.jetty.websocket.api.Session;
import org.eclipse.jetty.websocket.api.annotations.WebSocket;

/**
 * A wrapper for web socket handler classes/instances.
 */
public interface WebSocketHandlerWrapper {
    
    /**
     * Gets the actual handler - if necessary, instantiating an object.
     * 
     * @return The handler instance.
     */
    Object getHandler();
    
    /**
     * @return the class of the handler
     */
    Class<?> getHandlerClass();

    /**
     * @return true if the application supplied the handler as an instance, false if it supplied the class
     */
    boolean isInstance();

    /**
     * @return true if the handler is an endpoint of Jakarta WebSocket, false if it uses the Jetty WebSocket API
     */
    default boolean isJakartaEndpoint() {
        return isJakartaEndpoint(getHandlerClass());
    }

    /**
     * Tells if a class is an endpoint of Jakarta WebSocket: annotated with {@code @ServerEndpoint} or a subclass
     * of {@code jakarta.websocket.Endpoint}. The classes are compared by name, so that Jakarta WebSocket, which is
     * an optional dependency, is not needed to answer.
     */
    static boolean isJakartaEndpoint(Class<?> handlerClass) {
        for (Annotation annotation : handlerClass.getAnnotations()) {
            if (annotation.annotationType().getName().equals("jakarta.websocket.server.ServerEndpoint")) {
                return true;
            }
        }
        for (Class<?> type = handlerClass; type != null; type = type.getSuperclass()) {
            if (type.getName().equals("jakarta.websocket.Endpoint")) {
                return true;
            }
        }
        return false;
    }

    static void validateHandlerClass(Class<?> handlerClass) {
        boolean valid = Session.Listener.class.isAssignableFrom(handlerClass)
                || handlerClass.isAnnotationPresent(WebSocket.class)
                || isJakartaEndpoint(handlerClass);
        if (!valid) {
            throw new IllegalArgumentException(
                    "WebSocket handler must be a Jakarta WebSocket endpoint ('@ServerEndpoint' or 'Endpoint'), "
                        + "or implement 'Session.Listener' or be annotated as '@WebSocket' (Jetty WebSocket API)");
        }
    }

}
