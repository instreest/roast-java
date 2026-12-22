/*
 * Copyright 2011- Per Wendel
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
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver.jetty;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;

import jakarta.servlet.SessionCookieConfig;

import org.eclipse.jetty.server.Connector;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.handler.GracefulHandler;
import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.util.VirtualThreads;
import org.eclipse.jetty.util.thread.ThreadPool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.instreest.roast.CookieOptions;
import io.github.instreest.roast.MultipartOptions;
import io.github.instreest.roast.embeddedserver.EmbeddedServer;
import io.github.instreest.roast.embeddedserver.jetty.websocket.WebSocketHandlerWrapper;
import io.github.instreest.roast.embeddedserver.jetty.websocket.WebSocketServletContextHandlerFactory;
import io.github.instreest.roast.ssl.SslStores;

/**
 * Roast server implementation
 *
 * @author Per Wendel
 */
public class EmbeddedJettyServer implements EmbeddedServer {

    private static final String NAME = "Roast";
    private static final String VIRTUAL_THREAD_PREFIX = "roast-virtual-";
    private static final Duration DEFAULT_STOP_TIMEOUT = Duration.ofSeconds(30);

    private final JettyServerFactory serverFactory;
    private final Handler handler;
    private Server server;

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    private Map<String, WebSocketHandlerWrapper> webSocketHandlers;
    private Optional<Long> webSocketIdleTimeoutMillis;

    private ThreadPool threadPool = null;
    private boolean trustForwardHeaders = false; // forwarded headers can be sent by any client
    private boolean virtualThreads = true; // true by default
    private boolean http2 = true; // true by default, only used by secure connectors
    private Duration stopTimeout = DEFAULT_STOP_TIMEOUT;
    private String sessionCookieName;
    private CookieOptions sessionCookieOptions;
    private MultipartOptions multipartOptions;

    public EmbeddedJettyServer(JettyServerFactory serverFactory, Handler handler) {
        this.serverFactory = serverFactory;
        this.handler = handler;
    }

    @Override
    public void configureWebSockets(Map<String, WebSocketHandlerWrapper> webSocketHandlers,
                                    Optional<Long> webSocketIdleTimeoutMillis) {

        this.webSocketHandlers = webSocketHandlers;
        this.webSocketIdleTimeoutMillis = webSocketIdleTimeoutMillis;
    }

    @Override
    public void trustForwardHeaders(boolean trust) {
        this.trustForwardHeaders = trust;
    }

    @Override
    public void virtualThreads(boolean enabled) {
        this.virtualThreads = enabled;
    }

    @Override
    public void http2(boolean enabled) {
        this.http2 = enabled;
    }

    @Override
    public void stopTimeout(Duration timeout) {
        this.stopTimeout = timeout;
    }

    @Override
    public void multipart(MultipartOptions options) {
        this.multipartOptions = options;
    }

    @Override
    public void sessionCookie(String name, CookieOptions options) {
        this.sessionCookieName = name;
        this.sessionCookieOptions = options;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int ignite(String host,
                      int port,
                      SslStores sslStores,
                      int maxThreads,
                      int minThreads,
                      int threadIdleTimeoutMillis) throws Exception {

        boolean hasCustomizedConnectors = false;

        // Create instance of jetty server with either default or supplied queued thread pool
        if(threadPool == null) {
            server = serverFactory.create(maxThreads, minThreads, threadIdleTimeoutMillis);

            // Requests are handled on virtual threads, the thread pool keeps doing the internal work of the server
            // (accepting and selecting connections). A thread pool supplied by the application is left as it is.
            if (virtualThreads
                && server.getThreadPool() instanceof VirtualThreads.Configurable configurable
                && configurable.getVirtualThreadsExecutor() == null) {
                configurable.setVirtualThreadsExecutor(
                    Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name(VIRTUAL_THREAD_PREFIX, 0).factory()));
            }
        } else {
            server = serverFactory.create(threadPool);
        }

        ServerConnector connector;

        if (sslStores == null) {
            connector = SocketConnectorFactory.createSocketConnector(server, host, port, trustForwardHeaders);
        } else {
            connector = SocketConnectorFactory.createSecureSocketConnector(server, host, port, sslStores, trustForwardHeaders, http2);
        }

        Connector[] previousConnectors = server.getConnectors();
        server = connector.getServer();
        if (previousConnectors.length != 0) {
            server.setConnectors(previousConnectors);
            hasCustomizedConnectors = true;
        } else {
            server.setConnectors(new Connector[] {connector});
        }

        // Errors that Jetty answers itself (e.g. a malformed request) do not describe the server either. An error
        // handler that the application set on its own server (JettyServerFactory) is kept.
        if (server.getErrorHandler() == null) {
            server.setErrorHandler(new PlainErrorHandler());
        }

        configureSessionCookie();
        configureMultipart();

        Handler requestHandler = withWebSockets(handler);

        if (stopTimeout.isPositive()) {
            // Graceful stop: connections are no longer accepted, requests that are being handled get the time to
            // complete. The same happens when the JVM is shut down (SIGTERM, Ctrl+C).
            server.setHandler(new GracefulHandler(requestHandler));
            server.setStopTimeout(stopTimeout.toMillis());
            server.setStopAtShutdown(true);
        } else {
            server.setHandler(requestHandler);
        }

        server.start();

        logger.info("== {} has ignited ...", NAME);
        if (hasCustomizedConnectors) {
            logger.info(">> Listening on Custom Server ports!");
        } else {
            // With port 0 the operating system has chosen a free port when the connector was opened.
            port = connector.getLocalPort();
            logger.info(">> Listening on {}:{}", host, port);
        }

        return port;
    }

    private void configureMultipart() {
        if (multipartOptions == null) {
            return;
        }
        if (!(handler instanceof JettyHandler jettyHandler)) {
            throw new IllegalStateException("Multipart requests can only be configured on a JettyHandler");
        }
        jettyHandler.setMultipartConfig(multipartOptions.toMultipartConfigElement());
    }

    private void configureSessionCookie() {
        if (sessionCookieName == null && sessionCookieOptions == null) {
            return;
        }
        if (!(handler instanceof ServletContextHandler servletContextHandler)) {
            throw new IllegalStateException("The session cookie can only be configured on a ServletContextHandler");
        }
        SessionCookieConfig sessionCookie = servletContextHandler.getSessionHandler().getSessionCookieConfig();
        if (sessionCookieName != null) {
            sessionCookie.setName(sessionCookieName);
        }
        if (sessionCookieOptions != null) {
            sessionCookieOptions.applyTo(sessionCookie);
        }
    }

    /**
     * Adds the web sockets, which are tried after the routes, to the handler.
     */
    private Handler withWebSockets(Handler handler) {
        if (webSocketHandlers == null) {
            return handler;
        }

        if (handler instanceof ServletContextHandler servletContextHandler) {
            // The WebSocket upgrade filter is added after the already registered (Roast) filters of the context,
            // so web sockets are still tried last.
            if (!WebSocketServletContextHandlerFactory.configure(servletContextHandler,
                                                                 webSocketHandlers,
                                                                 webSocketIdleTimeoutMillis)) {
                logger.error("web sockets could not be configured, they will not be available");
            }
            return handler;
        }

        ServletContextHandler webSocketServletContextHandler =
            WebSocketServletContextHandlerFactory.create(webSocketHandlers, webSocketIdleTimeoutMillis);

        // WebSocket handler must be the last one
        return webSocketServletContextHandler == null
            ? handler
            : new Handler.Sequence(handler, webSocketServletContextHandler);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void join() throws InterruptedException {
        server.join();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void extinguish() {
        logger.info(">>> {} shutting down ...", NAME);
        try {
            if (server != null) {
                server.stop();
            }
        } catch (TimeoutException e) {
            // The server is stopped; what was still being handled has been aborted.
            logger.warn("requests were still being handled after the stop timeout of {} ms and have been aborted",
                        stopTimeout.toMillis());
        } catch (Exception e) {
            // The application decides what a failed stop means, the JVM is not exited here.
            logger.error("stop failed", e);
        }
        logger.info("done");
    }

    @Override
    public int activeThreadCount() {
        if (server == null) {
            return 0;
        }
        return server.getThreadPool().getThreads() - server.getThreadPool().getIdleThreads();
    }

    /**
     * Sets optional thread pool for jetty server.  This is useful for overriding the default thread pool
     * behaviour for example io.dropwizard.metrics.jetty9.InstrumentedQueuedThreadPool.
     * @param threadPool thread pool
     * @return Builder pattern - returns this instance
     */
    public EmbeddedJettyServer withThreadPool(ThreadPool threadPool) {
        this.threadPool = threadPool;
        return this;
    }
}
