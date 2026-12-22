/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver.websocket;

import java.lang.annotation.Annotation;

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
        return isAnnotatedWith(handlerClass, "jakarta.websocket.server.ServerEndpoint")
            || isSubtypeOf(handlerClass, "jakarta.websocket.Endpoint");
    }

    /**
     * Tells if a class is a handler of the Jetty WebSocket API: annotated with {@code @WebSocket} or a
     * {@code Session.Listener}. Compared by name too: only the embedded Jetty server needs that API.
     */
    static boolean isJettyHandler(Class<?> handlerClass) {
        return isAnnotatedWith(handlerClass, "org.eclipse.jetty.websocket.api.annotations.WebSocket")
            || isSubtypeOf(handlerClass, "org.eclipse.jetty.websocket.api.Session$Listener");
    }

    private static boolean isAnnotatedWith(Class<?> type, String annotationName) {
        for (Annotation annotation : type.getAnnotations()) {
            if (annotation.annotationType().getName().equals(annotationName)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSubtypeOf(Class<?> type, String superTypeName) {
        if (type == null) {
            return false;
        }
        if (type.getName().equals(superTypeName) || isSubtypeOf(type.getSuperclass(), superTypeName)) {
            return true;
        }
        for (Class<?> implemented : type.getInterfaces()) {
            if (isSubtypeOf(implemented, superTypeName)) {
                return true;
            }
        }
        return false;
    }

    static void validateHandlerClass(Class<?> handlerClass) {
        boolean valid = isJakartaEndpoint(handlerClass) || isJettyHandler(handlerClass);
        if (!valid) {
            throw new IllegalArgumentException(
                    "WebSocket handler must be a Jakarta WebSocket endpoint ('@ServerEndpoint' or 'Endpoint'), "
                        + "or implement 'Session.Listener' or be annotated as '@WebSocket' (Jetty WebSocket API)");
        }
    }

}
