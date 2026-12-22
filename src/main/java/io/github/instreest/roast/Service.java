/*
 * Copyright 2015 - Per Wendel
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
package io.github.instreest.roast;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.net.ssl.SSLContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.instreest.roast.embeddedserver.EmbeddedServer;
import io.github.instreest.roast.embeddedserver.EmbeddedServers;
import io.github.instreest.roast.embeddedserver.websocket.WebSocketHandlerClassWrapper;
import io.github.instreest.roast.embeddedserver.websocket.WebSocketHandlerInstanceWrapper;
import io.github.instreest.roast.embeddedserver.websocket.WebSocketHandlerWrapper;
import io.github.instreest.roast.route.HttpMethod;
import io.github.instreest.roast.route.Routes;
import io.github.instreest.roast.route.ServletRoutes;
import io.github.instreest.roast.routematch.RouteMatch;
import io.github.instreest.roast.ssl.SslStores;
import io.github.instreest.roast.staticfiles.MimeType;
import io.github.instreest.roast.staticfiles.StaticFilesConfiguration;

import static java.util.Objects.requireNonNull;
import static io.github.instreest.roast.globalstate.ServletFlag.isRunningFromServlet;

/**
 * Represents a Roast server "session".
 * If a user wants multiple services in an application the method {@link Service#ignite()} should be statically
 * imported and used to create instances. The instance should typically be named so when prefixing the 'routing' methods
 * the semantic makes sense. For example 'http' is a good variable name since when adding routes it would be:
 * Service http = ignite();
 * ...
 * http.get("/hello", (q, a) {@literal ->} "Hello World");
 */
public final class Service extends Routable {
    private static final Logger LOG = LoggerFactory.getLogger("io.github.instreest.roast.Roast");

    public static final int DEFAULT_PORT = 4567;
    protected static final String DEFAULT_ACCEPT_TYPE = "*/*";

    protected boolean initialized = false;

    protected int port = DEFAULT_PORT;
    protected String ipAddress = "0.0.0.0";

    protected SslStores sslStores;

    protected Map<String, WebSocketHandlerWrapper> webSocketHandlers = null;

    protected int maxThreads = -1;
    protected int minThreads = -1;
    protected int threadIdleTimeoutMillis = -1;
    protected Optional<Long> webSocketIdleTimeoutMillis = Optional.empty();

    protected EmbeddedServer server;
    protected Deque<String> pathDeque = new ArrayDeque<>();
    protected Routes routes;

    private CountDownLatch initLatch = new CountDownLatch(1);
    private CountDownLatch stopLatch = new CountDownLatch(0);

    private Object embeddedServerIdentifier = EmbeddedServers.defaultIdentifier();

    public final Redirect redirect;
    public final StaticFiles staticFiles;

    private final StaticFilesConfiguration staticFilesConfiguration;
    private final ExceptionMapper exceptionMapper = new ExceptionMapper();

    // default exception handler during initialization phase
    private Consumer<Exception> initExceptionHandler = (e) -> {
        LOG.error("ignite failed", e);
        System.exit(100);
    };

    private boolean trustForwardHeaders = false;
    private boolean virtualThreads = true;
    private boolean http2 = true;
    private Duration stopTimeout = Duration.ofSeconds(30);
    private String sessionCookieName;
    private CookieOptions sessionCookieOptions;
    private MultipartOptions multipartOptions;

    /**
     * Creates a new Service (a Roast instance). This should be used instead of the static API if the user wants
     * multiple services in one process.
     *
     * @return the newly created object
     */
    public static Service ignite() {
        return new Service();
    }

    private Service() {
        redirect = Redirect.create(this);
        staticFiles = new StaticFiles();

        if (isRunningFromServlet()) {
            staticFilesConfiguration = StaticFilesConfiguration.servletInstance;
        } else {
            staticFilesConfiguration = StaticFilesConfiguration.create();
        }
    }

    /**
     * Set the identifier used to select the EmbeddedServer;
     * null for the default.
     *
     * @param obj the identifier passed to {@link EmbeddedServers}.
     */
    public synchronized void embeddedServerIdentifier(Object obj) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        embeddedServerIdentifier = obj;
    }

    /**
     * Get the identifier used to select the EmbeddedServer;
     * null for the default.
     */
    public synchronized Object embeddedServerIdentifier() {
        return embeddedServerIdentifier;
    }

    /**
     * Set the IP address that Roast should listen on. If not called the default
     * address is '0.0.0.0'. This has to be called before any route mapping is
     * done.
     *
     * @param ipAddress The ipAddress
     * @return the object with IP address set
     */
    public synchronized Service ipAddress(String ipAddress) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        this.ipAddress = ipAddress;

        return this;
    }

    /**
     * Set the port that Roast should listen on. If not called the default port
     * is 4567. This has to be called before any route mapping is done.
     * If provided port = 0 then the an arbitrary available port will be used.
     *
     * @param port The port number
     * @return the object with port set
     */
    public synchronized Service port(int port) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        this.port = port;
        return this;
    }

    /**
     * Retrieves the port that Roast is listening on.
     *
     * @return The port Roast server is listening on.
     * @throws IllegalStateException when the server is not started
     */
    public synchronized int port() {
        if (initialized) {
            return port;
        } else {
            throw new IllegalStateException("This must be done after route mapping has begun");
        }
    }

    /**
     * Set the connection to be secure, using the specified keystore and
     * truststore. This has to be called before any route mapping is done. You
     * have to supply a keystore file, truststore file is optional (keystore
     * will be reused). By default, client certificates are not checked.
     * This method is only relevant when using embedded Jetty servers. It should
     * not be used if you are using Servlets, where you will need to secure the
     * connection in the servlet container
     *
     * @param keystoreFile       The keystore file location as string
     * @param keystorePassword   the password for the keystore
     * @param truststoreFile     the truststore file location as string, leave null to reuse
     *                           keystore
     * @param truststorePassword the trust store password
     * @return the object with connection set to be secure
     */
    public synchronized Service secure(String keystoreFile,
                                       String keystorePassword,
                                       String truststoreFile,
                                       String truststorePassword) {
        return secure(keystoreFile, keystorePassword, null, truststoreFile, truststorePassword, false);
    }

    /**
     * Set the connection to be secure, using the specified keystore and
     * truststore. This has to be called before any route mapping is done. You
     * have to supply a keystore file, truststore file is optional (keystore
     * will be reused). By default, client certificates are not checked.
     * This method is only relevant when using embedded Jetty servers. It should
     * not be used if you are using Servlets, where you will need to secure the
     * connection in the servlet container
     *
     * @param keystoreFile       The keystore file location as string
     * @param keystorePassword   the password for the keystore
     * @param certAlias          the default certificate Alias
     * @param truststoreFile     the truststore file location as string, leave null to reuse
     *                           keystore
     * @param truststorePassword the trust store password
     * @return the object with connection set to be secure
     */
    public synchronized Service secure(String keystoreFile,
                                       String keystorePassword,
                                       String certAlias,
                                       String truststoreFile,
                                       String truststorePassword) {
        return secure(keystoreFile, keystorePassword, certAlias, truststoreFile, truststorePassword, false);
    }

    /**
     * Set the connection to be secure, using the specified keystore and
     * truststore. This has to be called before any route mapping is done. You
     * have to supply a keystore file, truststore file is optional (keystore
     * will be reused).
     * This method is only relevant when using embedded Jetty servers. It should
     * not be used if you are using Servlets, where you will need to secure the
     * connection in the servlet container
     *
     * @param keystoreFile       The keystore file location as string
     * @param keystorePassword   the password for the keystore
     * @param truststoreFile     the truststore file location as string, leave null to reuse
     *                           keystore
     * @param needsClientCert    Whether to require client certificate to be supplied in
     *                           request
     * @param truststorePassword the trust store password
     * @return the object with connection set to be secure
     */
    public synchronized Service secure(String keystoreFile,
                                       String keystorePassword,
                                       String truststoreFile,
                                       String truststorePassword,
                                       boolean needsClientCert) {
        return secure(keystoreFile, keystorePassword, null, truststoreFile, truststorePassword, needsClientCert);
    }

    /**
     * Set the connection to be secure, using the specified keystore and
     * truststore. This has to be called before any route mapping is done. You
     * have to supply a keystore file, truststore file is optional (keystore
     * will be reused).
     * This method is only relevant when using embedded Jetty servers. It should
     * not be used if you are using Servlets, where you will need to secure the
     * connection in the servlet container
     *
     * @param keystoreFile       The keystore file location as string
     * @param keystorePassword   the password for the keystore
     * @param certAlias          the default certificate Alias
     * @param truststoreFile     the truststore file location as string, leave null to reuse
     *                           keystore
     * @param needsClientCert    Whether to require client certificate to be supplied in
     *                           request
     * @param truststorePassword the trust store password
     * @return the object with connection set to be secure
     */
    public synchronized Service secure(String keystoreFile,
                                       String keystorePassword,
                                       String certAlias,
                                       String truststoreFile,
                                       String truststorePassword,
                                       boolean needsClientCert) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }

        if (keystoreFile == null) {
            throw new IllegalArgumentException(
                    "Must provide a keystore file to run secured");
        }

        sslStores = SslStores.create(keystoreFile, keystorePassword, certAlias, truststoreFile, truststorePassword, needsClientCert);
        return this;
    }

    /**
     * Set the connection to be secure, using an SSLContext of the JDK. This has to be called before any route mapping
     * is done. Everything about keys and trusted certificates is up to the context, for example several certificates,
     * keys that are not in a file, or certificates that are renewed while the server is running. Client certificates
     * are not requested.
     * This method is only relevant when using the embedded server.
     *
     * @param sslContext the context, already initialized with the key of the server
     * @return the object with connection set to be secure
     */
    public synchronized Service secure(SSLContext sslContext) {
        return secure(sslContext, false);
    }

    /**
     * Set the connection to be secure, using an SSLContext of the JDK. This has to be called before any route mapping
     * is done. Everything about keys and trusted certificates is up to the context, for example several certificates,
     * keys that are not in a file, or certificates that are renewed while the server is running.
     * This method is only relevant when using the embedded server.
     *
     * @param sslContext the context, already initialized with the key of the server
     * @param needsClientCert whether clients have to present a certificate that the context trusts
     * @return the object with connection set to be secure
     */
    public synchronized Service secure(SSLContext sslContext, boolean needsClientCert) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }

        sslStores = SslStores.create(sslContext, needsClientCert);
        return this;
    }

    /**
     * Configures the embedded web server's thread pool.
     *
     * @param maxThreads max nbr of threads.
     * @return the object with the embedded web server's thread pool configured
     */
    public synchronized Service threadPool(int maxThreads) {
        return threadPool(maxThreads, -1, -1);
    }

    /**
     * Configures the embedded web server's thread pool.
     *
     * @param maxThreads        max nbr of threads.
     * @param minThreads        min nbr of threads.
     * @param idleTimeoutMillis thread idle timeout (ms).
     * @return the object with the embedded web server's thread pool configured
     */
    public synchronized Service threadPool(int maxThreads, int minThreads, int idleTimeoutMillis) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }

        this.maxThreads = maxThreads;
        this.minThreads = minThreads;
        this.threadIdleTimeoutMillis = idleTimeoutMillis;

        return this;
    }

    /**
     * Sets if the embedded web server handles requests on virtual threads. This is the default.
     * <p>
     * With virtual threads the thread pool configured by {@link #threadPool(int, int, int)} is only used for the
     * internal work of the server and does not limit the number of requests that are handled at the same time.
     * When disabled, requests are handled on the platform threads of that thread pool.
     *
     * @param virtualThreads true to handle requests on virtual threads, false to use platform threads
     * @return the object with the use of virtual threads configured
     */
    public synchronized Service virtualThreads(boolean virtualThreads) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }

        this.virtualThreads = virtualThreads;

        return this;
    }

    /**
     * Sets if the embedded web server offers HTTP/2 on secure connections (see {@link #secure}). This is the
     * default: a client that supports HTTP/2 uses it, any other client keeps using HTTP/1.1.
     * <p>
     * Connections that are not secured always use HTTP/1.1. So do secure connections when Jetty does not find its
     * HTTP/2 or ALPN module on the class path: a warning is logged and only HTTP/1.1 is offered.
     *
     * @param http2 true to offer HTTP/2 in addition to HTTP/1.1, false to only offer HTTP/1.1
     * @return the object with the use of HTTP/2 configured
     */
    public synchronized Service http2(boolean http2) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }

        this.http2 = http2;

        return this;
    }

    /**
     * Sets how long the embedded web server waits for requests that are being handled when it is stopped, by
     * {@link #stop()} or because the JVM is shut down. While it waits, new connections are no longer accepted.
     * Requests that have not completed when the time is up are aborted. The default is 30 seconds.
     * <p>
     * With {@link Duration#ZERO} the server is stopped at once, and it is not stopped when the JVM is shut down.
     * <p>
     * A route or filter must not call {@link System#exit}: the JVM would wait for the server, and the server for
     * that request, until this time has passed. It calls {@link #stop()} instead, which returns at once.
     *
     * @param stopTimeout the time to wait, must not be negative
     * @return the object with the stop timeout configured
     */
    public synchronized Service stopTimeout(Duration stopTimeout) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        if (stopTimeout == null || stopTimeout.isNegative()) {
            throw new IllegalArgumentException("The stop timeout must not be null or negative");
        }

        this.stopTimeout = stopTimeout;

        return this;
    }

    /**
     * Sets the attributes of the session cookie of the embedded web server. Attributes that are not set keep their
     * default: the session cookie is {@code HttpOnly} and {@code SameSite=Lax}, and it is {@code Secure} when the
     * request is.
     * <pre>{@code
     * sessionCookie(CookieOptions.create().secure(true).sameSite(SameSite.STRICT));
     * }</pre>
     * In an external container the session cookie is configured in {@code web.xml} ({@code <cookie-config>}).
     *
     * @param options the attributes of the session cookie
     * @return the object with the session cookie configured
     */
    public synchronized Service sessionCookie(CookieOptions options) {
        return sessionCookie(null, options);
    }

    /**
     * Sets the name and the attributes of the session cookie of the embedded web server, see
     * {@link #sessionCookie(CookieOptions)}.
     *
     * @param name    the name of the session cookie, null to keep the default (JSESSIONID)
     * @param options the attributes of the session cookie
     * @return the object with the session cookie configured
     */
    public synchronized Service sessionCookie(String name, CookieOptions options) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        if (isRunningFromServlet()) {
            throw new IllegalStateException(
                "The session cookie of an external container is configured in web.xml (<cookie-config>)");
        }
        requireNonNull(options, "The cookie options cannot be null");
        options.validate();

        this.sessionCookieName = name;
        this.sessionCookieOptions = options;

        return this;
    }

    /**
     * Allows multipart requests (file uploads) on the embedded web server, within the given limits. Without this
     * call multipart requests are not read: {@link Request#part(String)} fails.
     * <pre>{@code
     * multipart(MultipartOptions.create().maxFileSize(10_000_000).maxRequestSize(20_000_000));
     * }</pre>
     * In an external container multipart requests are configured in {@code web.xml} ({@code <multipart-config>}
     * of the servlet the requests are mapped to).
     *
     * @param options where uploaded files are stored and how large they can be
     * @return the object with multipart requests configured
     */
    public synchronized Service multipart(MultipartOptions options) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        if (isRunningFromServlet()) {
            throw new IllegalStateException(
                "Multipart requests of an external container are configured in web.xml (<multipart-config>)");
        }
        requireNonNull(options, "The multipart options cannot be null");

        this.multipartOptions = options;

        return this;
    }

    /**
     * Sets the folder in classpath serving static files. Observe: this method
     * must be called before all other methods.
     *
     * @param folder the folder in classpath.
     * @return the object with folder set
     */
    public synchronized Service staticFileLocation(String folder) {
        if (initialized && !isRunningFromServlet()) {
            throwBeforeRouteMappingException();
        }

        if (!staticFilesConfiguration.isStaticResourcesSet()) {
            staticFilesConfiguration.configure(folder);
        } else {
            LOG.warn("Static file location has already been set");
        }
        return this;
    }

    /**
     * Sets the external folder serving static files. <b>Observe: this method
     * must be called before all other methods.</b>
     *
     * @param externalFolder the external folder serving static files.
     * @return the object with external folder set
     */
    public synchronized Service externalStaticFileLocation(String externalFolder) {
        if (initialized && !isRunningFromServlet()) {
            throwBeforeRouteMappingException();
        }

        if (!staticFilesConfiguration.isExternalStaticResourcesSet()) {
            staticFilesConfiguration.configureExternal(externalFolder);
        } else {
            LOG.warn("External static file location has already been set");
        }
        return this;
    }

    /**
     * Unmaps a particular route from the collection of those that have been previously routed.
     * Search for previously established routes using the given path and unmaps any matches that are found.
     *
     * @param path the route path
     * @return <tt>true</tt> if this is a matching route which has been previously routed
     * @throws IllegalArgumentException if <tt>path</tt> is null or blank
     */
    public boolean unmap(String path) {
        return routes.remove(path);
    }

    /**
     * Unmaps a particular route from the collection of those that have been previously routed.
     * Search for previously established routes using the given path and HTTP method, unmaps any
     * matches that are found.
     *
     * @param path       the route path
     * @param httpMethod the http method
     * @return <tt>true</tt> if this is a matching route that has been previously routed
     * @throws IllegalArgumentException if <tt>path</tt> is null or blank or if <tt>httpMethod</tt> is null, blank,
     *                                  or an invalid HTTP method
     */
    public boolean unmap(String path, String httpMethod) {
        return routes.remove(path, httpMethod);
    }

    /**
     * Maps the given path to the given WebSocket handler class. The class is either
     * <ul>
     * <li>an endpoint of Jakarta WebSocket: annotated with {@code @ServerEndpoint} or a subclass of
     * {@code jakarta.websocket.Endpoint}. A new instance is created for every connection, and the path can contain
     * parameters ({@code /rooms/{room}}). The path of the annotation has to be the path given here. This needs the
     * dependency {@code org.eclipse.jetty.ee11.websocket:jetty-ee11-websocket-jakarta-server}.</li>
     * <li>a handler of the Jetty WebSocket API: annotated with {@code @WebSocket} or a {@code Session.Listener}.
     * One instance handles all connections.</li>
     * </ul>
     * Routes are tried before web sockets.
     * <p>
     * This is currently only available in the embedded server mode.
     *
     * @param path         the WebSocket path.
     * @param handlerClass the handler class that will manage the WebSocket connection to the given path.
     */
    public void webSocket(String path, Class<?> handlerClass) {
        addWebSocketHandler(path, new WebSocketHandlerClassWrapper(handlerClass));
    }

    /**
     * Maps the given path to the given WebSocket handler instance, see {@link #webSocket(String, Class)}. The
     * instance handles all connections, also when it is an endpoint of Jakarta WebSocket.
     * <p>
     * This is currently only available in the embedded server mode.
     *
     * @param path    the WebSocket path.
     * @param handler the handler instance that will manage the WebSocket connection to the given path.
     */
    public void webSocket(String path, Object handler) {
        addWebSocketHandler(path, new WebSocketHandlerInstanceWrapper(handler));
    }

    private synchronized void addWebSocketHandler(String path, WebSocketHandlerWrapper handlerWrapper) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        if (isRunningFromServlet()) {
            throw webSocketsBelongToTheContainer();
        }
        requireNonNull(path, "WebSocket path cannot be null");
        if (webSocketHandlers == null) {
            webSocketHandlers = new HashMap<>();
        }

        webSocketHandlers.put(path, handlerWrapper);
    }

    /**
     * Sets the max idle timeout in milliseconds for WebSocket connections, of both WebSocket APIs.
     *
     * @param timeoutMillis The max idle timeout in milliseconds.
     * @return the object with max idle timeout set for WebSocket connections
     */
    public synchronized Service webSocketIdleTimeoutMillis(long timeoutMillis) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        if (isRunningFromServlet()) {
            throw webSocketsBelongToTheContainer();
        }
        webSocketIdleTimeoutMillis = Optional.of(timeoutMillis);
        return this;
    }

    /**
     * Maps 404 errors to the provided custom page
     *
     * @param page the custom 404 error page.
     */
    public synchronized void notFound(String page) {
        CustomErrorPages.add(404, page);
    }

    /**
     * Maps 500 internal server errors to the provided custom page
     *
     * @param page the custom 500 internal server error page.
     */
    public synchronized void internalServerError(String page) {
        CustomErrorPages.add(500, page);
    }

    /**
     * Maps 404 errors to the provided route.
     */
    public synchronized void notFound(Route route) {
        CustomErrorPages.add(404, route);
    }

    /**
     * Maps 500 internal server errors to the provided route.
     */
    public synchronized void internalServerError(Route route) {
        CustomErrorPages.add(500, route);
    }

    /**
     * Waits for the server to be initialized.
     * If it's already initialized will return immediately
     */
    public void awaitInitialization() {
        if (!initialized) {
    	        throw new IllegalStateException("Server has not been properly initialized");
        }

        try {
            initLatch.await();
        } catch (InterruptedException e) {
            LOG.info("Interrupted by another thread");
            Thread.currentThread().interrupt();
        }
    }

    private static IllegalStateException webSocketsBelongToTheContainer() {
        return new IllegalStateException(
            "webSocket(...) and its options are only supported with the embedded server. An external container deploys "
                + "the classes of the web application that are annotated with @ServerEndpoint itself.");
    }

    private void throwBeforeRouteMappingException() {
        throw new IllegalStateException(
                "This must be done before route mapping has begun");
    }

    private boolean hasMultipleHandlers() {
        return webSocketHandlers != null;
    }


    /**
     * Stops the Roast server and clears all routes.
     */
    public synchronized void stop() {
    	if (!initialized) {
    		return;
    	}
        initiateStop();
    }

    /**
     * Waits for the Roast server to stop.
     * <b>Warning:</b> this method should not be called from a request handler.
     */
    public void awaitStop() {
        try {
            stopLatch.await();
        } catch (InterruptedException e) {
            LOG.warn("Interrupted by another thread");
            Thread.currentThread().interrupt();
        }
    }

    private void initiateStop() {
    	stopLatch = new CountDownLatch(1);
        Thread stopThread = new Thread(() -> {
            if (server != null) {
                server.extinguish();
                initLatch = new CountDownLatch(1);
            }

            routes.clear();
            exceptionMapper.clear();
            staticFilesConfiguration.clear();
            initialized = false;
            stopLatch.countDown();
        });
        stopThread.start();
    }

    /**
     * Add a path-prefix to the routes declared in the routeGroup
     * The path() method adds a path-fragment to a path-stack, adds
     * routes from the routeGroup, then pops the path-fragment again.
     * It's used for separating routes into groups, for example:
     * path("/api/email", () -> {
     * ....post("/add",       EmailApi::addEmail);
     * ....put("/change",     EmailApi::changeEmail);
     * ....etc
     * });
     * Multiple path() calls can be nested.
     *
     * @param path       the path to prefix routes with
     * @param routeGroup group of routes (can also contain path() calls)
     */
    public void path(String path, RouteGroup routeGroup) {
        pathDeque.addLast(path);
        routeGroup.addRoutes();
        pathDeque.removeLast();
    }

    public String getPaths() {
        return pathDeque.stream().collect(Collectors.joining(""));
    }
    /**
     * @return all routes information from this service
     */
    public List<RouteMatch> routes() {
        return routes.findAll();
    }

    @Override
    public void addRoute(HttpMethod httpMethod, RouteImpl route) {
        init();
        routes.add(httpMethod, route.withPrefix(getPaths()));
    }

    @Override
    public void addFilter(HttpMethod httpMethod, FilterImpl filter) {
        init();
        routes.add(httpMethod, filter.withPrefix(getPaths()));
    }

    public synchronized void init() {
        if (!initialized) {

            initializeRouteMatcher();

            if (!isRunningFromServlet()) {
                new Thread(this::runEmbeddedServer).start();
            }
            initialized = true;
        }
    }

    /**
     * Starts the embedded server and waits until it has stopped. Runs on a thread of its own.
     */
    private void runEmbeddedServer() {
        try {
            EmbeddedServers.initialize();

            if (embeddedServerIdentifier == null) {
                embeddedServerIdentifier = EmbeddedServers.defaultIdentifier();
            }

            server = EmbeddedServers.create(embeddedServerIdentifier,
                                            routes,
                                            exceptionMapper,
                                            staticFilesConfiguration,
                                            hasMultipleHandlers());

            server.configureWebSockets(webSocketHandlers, webSocketIdleTimeoutMillis);
            server.trustForwardHeaders(trustForwardHeaders);
            server.virtualThreads(virtualThreads);
            server.http2(http2);
            server.stopTimeout(stopTimeout);
            if (multipartOptions != null) {
                server.multipart(multipartOptions);
            }
            if (sessionCookieOptions != null) {
                server.sessionCookie(sessionCookieName, sessionCookieOptions);
            }

            port = server.ignite(
                    ipAddress,
                    port,
                    sslStores,
                    maxThreads,
                    minThreads,
                    threadIdleTimeoutMillis);
        } catch (Exception e) {
            // Nothing is listening, so there is nothing to wait for
            initExceptionHandler.accept(e);
            initLatch.countDown();
            return;
        }

        initLatch.countDown();
        try {
            server.join();
        } catch (InterruptedException e) {
            LOG.error("server interrupted", e);
            Thread.currentThread().interrupt();
        }
    }

    private void initializeRouteMatcher() {
        if (isRunningFromServlet()) {
            routes = ServletRoutes.get();
        } else {
            routes = Routes.create();
        }
    }

    /**
     * @return The approximate number of currently active threads in the embedded Jetty server
     */
    public synchronized int activeThreadCount() {
        if (server != null) {
            return server.activeThreadCount();
        }
        return 0;
    }

    //////////////////////////////////////////////////
    // EXCEPTION mapper
    //////////////////////////////////////////////////

    /**
     * Maps an exception handler to be executed when an exception occurs during routing
     *
     * @param exceptionClass the exception class
     * @param handler        The handler
     */
    public synchronized <T extends Exception> void exception(Class<T> exceptionClass, ExceptionHandler<? super T> handler) {
        // wrap
        ExceptionHandlerImpl wrapper = new ExceptionHandlerImpl<T>(exceptionClass) {
            @Override
            public void handle(T exception, Request request, Response response) {
                handler.handle(exception, request, response);
            }
        };

        exceptionMapper.map(exceptionClass, wrapper);
    }

    //////////////////////////////////////////////////
    // HALT methods
    //////////////////////////////////////////////////

    /**
     * Immediately stops a request within a filter or route
     * NOTE: When using this don't catch exceptions of type HaltException, or if catched, re-throw otherwise
     * halt will not work
     *
     * @return HaltException object
     */
    public HaltException halt() {
        throw new HaltException();
    }

    /**
     * Immediately stops a request within a filter or route with specified status code
     * NOTE: When using this don't catch exceptions of type HaltException, or if catched, re-throw otherwise
     * halt will not work
     *
     * @param status the status code
     * @return HaltException object with status code set
     */
    public HaltException halt(int status) {
        throw new HaltException(status);
    }

    /**
     * Immediately stops a request within a filter or route with specified body content
     * NOTE: When using this don't catch exceptions of type HaltException, or if catched, re-throw otherwise
     * halt will not work
     *
     * @param body The body content
     * @return HaltException object with body set
     */
    public HaltException halt(String body) {
        throw new HaltException(body);
    }

    /**
     * Immediately stops a request within a filter or route with specified status code and body content
     * NOTE: When using this don't catch exceptions of type HaltException, or if catched, re-throw otherwise
     * halt will not work
     *
     * @param status The status code
     * @param body   The body content
     * @return HaltException object with status and body set
     */
    public HaltException halt(int status, String body) {
        throw new HaltException(status, body);
    }

    /**
     * Sets Roast to trust the HTTP headers that are commonly used in reverse proxies (Forwarded, X-Forwarded-For,
     * X-Forwarded-Proto, X-Forwarded-Host, ...): the scheme, host and client address of a request are then taken
     * from these headers.
     * <p>
     * The headers are not trusted by default, because any client can send them. Only call this when the server is
     * behind a reverse proxy that sets or removes these headers on every request and cannot be bypassed.
     */
    public synchronized Service trustForwardHeaders() {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        this.trustForwardHeaders = true;

        return this;
    }

    /**
     * Sets Roast to NOT trust the HTTP headers that are commonly used in reverse proxies. This is the default.
     */
    public synchronized Service untrustForwardHeaders() {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        this.trustForwardHeaders = false;

        return this;
    }

    /**
     * Overrides default exception handler during initialization phase
     *
     * @param initExceptionHandler The custom init exception handler
     */
    public void initExceptionHandler(Consumer<Exception> initExceptionHandler) {
        if (initialized) {
            throwBeforeRouteMappingException();
        }
        this.initExceptionHandler = initExceptionHandler;
    }

    /**
     * Provides static files utility methods.
     */
    public final class StaticFiles {

        /**
         * Sets the folder in classpath serving static files. Observe: this method
         * must be called before all other methods.
         *
         * @param folder the folder in classpath.
         */
        public void location(String folder) {
            staticFileLocation(folder);
        }

        /**
         * Sets the external folder serving static files. <b>Observe: this method
         * must be called before all other methods.</b>
         *
         * @param externalFolder the external folder serving static files.
         */
        public void externalLocation(String externalFolder) {
            externalStaticFileLocation(externalFolder);
        }

        /**
         * Puts custom headers for static resources. If the headers previously contained mapping for
         * a specific key in the provided headers map, the old value is replaced by the specified value.
         *
         * @param headers the headers to set on static resources
         */
        public void headers(Map<String, String> headers) {
            staticFilesConfiguration.putCustomHeaders(headers);
        }

        /**
         * Puts custom header for static resources. If the headers previously contained a mapping for
         * the key, the old value is replaced by the specified value.
         *
         * @param key   the key
         * @param value the value
         */
        public void header(String key, String value) {
            staticFilesConfiguration.putCustomHeader(key, value);
        }

        /**
         * Sets the expire-time for static resources
         *
         * @param seconds the expire time in seconds
         */
        @Experimental("Functionality will not be removed. The API might change")
        public void expireTime(long seconds) {
            staticFilesConfiguration.setExpireTimeSeconds(seconds);
        }

        /**
         * Maps an extension to a mime-type. This will overwrite any previous mappings.
         *
         * @param extension the extension to be mapped
         * @param mimeType  the mime-type for the extension
         */
        public void registerMimeType(String extension, String mimeType) {
            MimeType.register(extension, mimeType);
        }

        /**
         * Disables the automatic setting of Content-Type header made from a guess based on extension.
         */
        public void disableMimeTypeGuessing() {
            MimeType.disableGuessing();
        }

    }
}
