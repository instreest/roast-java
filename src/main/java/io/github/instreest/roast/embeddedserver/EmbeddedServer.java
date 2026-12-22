/*
 * Copyright 2016 - Per Wendel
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
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import io.github.instreest.roast.CookieOptions;
import io.github.instreest.roast.MultipartOptions;
import io.github.instreest.roast.embeddedserver.jetty.websocket.WebSocketHandlerWrapper;
import io.github.instreest.roast.ssl.SslStores;

/**
 * Represents an embedded server that can be used in Roast. (this is currently Jetty by default).
 */
public interface EmbeddedServer {

    /**
     * Ignites the embedded server, listening on the specified port, running SSL secured with the specified keystore
     * and truststore.  If truststore is null, keystore is reused.
     *
     * @param host                    The address to listen on
     * @param port                    - the port
     * @param sslStores               - The SSL sslStores.
     * @param maxThreads              - max nbr of threads.
     * @param minThreads              - min nbr of threads.
     * @return The port number the server was launched on.
     */
    int ignite(String host,
                   int port,
                   SslStores sslStores,
                   int maxThreads,
                   int minThreads,
                   int threadIdleTimeoutMillis) throws Exception;


    /**
     * Sets if the headers of reverse proxies (Forwarded, X-Forwarded-*) are trusted. Must be called before ignite().
     * Not trusted unless this is called with true.
     *
     * @param trust true to take scheme, host and client address from these headers
     */
    default void trustForwardHeaders(boolean trust) {

    }

    /**
     * Sets if requests are handled on virtual threads. Does nothing if the server does not support it.
     * Must be called before ignite().
     *
     * @param enabled true to handle requests on virtual threads
     */
    default void virtualThreads(boolean enabled) {

    }

    /**
     * Sets if HTTP/2 is offered on secure connections. Does nothing if the server does not support it.
     * Must be called before ignite().
     *
     * @param enabled true to offer HTTP/2 in addition to HTTP/1.1
     */
    default void http2(boolean enabled) {

    }

    /**
     * Sets the name and the attributes of the session cookie. Must be called before ignite().
     *
     * @param name    the name of the session cookie, null to keep the name of the server
     * @param options the attributes of the session cookie, attributes that are not set keep their default
     * @throws UnsupportedOperationException if the server cannot configure its session cookie
     */
    default void sessionCookie(String name, CookieOptions options) {
        throw new UnsupportedOperationException("This embedded server cannot configure the session cookie");
    }

    /**
     * Allows multipart requests (file uploads) within the given limits. Must be called before ignite().
     *
     * @param options where uploaded files are stored and how large they can be
     * @throws UnsupportedOperationException if the server cannot configure multipart requests
     */
    default void multipart(MultipartOptions options) {
        throw new UnsupportedOperationException("This embedded server cannot configure multipart requests");
    }

    /**
     * Sets how long requests that are being handled get to complete when the server is stopped. Does nothing if
     * the server does not support it. Must be called before ignite().
     *
     * @param timeout the time to wait, zero to stop at once
     */
    default void stopTimeout(Duration timeout) {

    }

    /**
     * Configures the web sockets for the embedded server.
     *
     * @param webSocketHandlers          - web socket handlers.
     * @param webSocketIdleTimeoutMillis - Optional WebSocket idle timeout (ms).
     */
    default void configureWebSockets(Map<String, WebSocketHandlerWrapper> webSocketHandlers,
                                     Optional<Long> webSocketIdleTimeoutMillis) {

        NotSupportedException.raise(getClass().getSimpleName(), "Web Sockets");
    }

    /**
     * Joins the embedded server thread(s).
     */
    void join() throws InterruptedException;

    /**
     * Extinguish the embedded server.
     */
    void extinguish();

    /**
     *
     * @return The approximate number of currently active threads
     */
    int activeThreadCount();
}
