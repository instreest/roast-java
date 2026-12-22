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
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver.jetty;

import org.eclipse.jetty.alpn.server.ALPNServerConnectionFactory;
import org.eclipse.jetty.http2.server.HTTP2ServerConnectionFactory;
import org.eclipse.jetty.server.ForwardedRequestCustomizer;
import org.eclipse.jetty.server.HttpConfiguration;
import org.eclipse.jetty.server.HttpConnectionFactory;
import org.eclipse.jetty.server.SecureRequestCustomizer;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.SslConnectionFactory;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.instreest.roast.ssl.SslStores;
import io.github.instreest.roast.utils.Assert;

/**
 * Creates socket connectors.
 */
public class SocketConnectorFactory {

    private static final Logger LOG = LoggerFactory.getLogger(SocketConnectorFactory.class);

    /**
     * Creates an ordinary, non-secured Jetty server connector (HTTP/1.1).
     *
     * @param server              Jetty server
     * @param host                host
     * @param port                port
     * @param trustForwardHeaders if the headers of reverse proxies (Forwarded, X-Forwarded-*) are trusted
     * @return - a server connector
     */
    public static ServerConnector createSocketConnector(Server server, String host, int port, boolean trustForwardHeaders) {
        Assert.notNull(server, "'server' must not be null");
        Assert.notNull(host, "'host' must not be null");

        HttpConnectionFactory http11 = new HttpConnectionFactory(createHttpConfiguration(trustForwardHeaders, false));
        ServerConnector connector = new ServerConnector(server, http11);
        initializeConnector(connector, host, port);
        return connector;
    }

    /**
     * Creates a secured Jetty server connector. An SSLContext or a keystore is required, a truststore is
     * optional. If truststore not specified keystore will be reused.
     *
     * @param server              Jetty server
     * @param sslStores           the security sslStores.
     * @param host                host
     * @param port                port
     * @param trustForwardHeaders if the headers of reverse proxies (Forwarded, X-Forwarded-*) are trusted
     * @param http2               if HTTP/2 is offered in addition to HTTP/1.1; the client chooses with ALPN
     * @return a secured server connector
     */
    public static ServerConnector createSecureSocketConnector(Server server,
                                                              String host,
                                                              int port,
                                                              SslStores sslStores,
                                                              boolean trustForwardHeaders,
                                                              boolean http2) {
        Assert.notNull(server, "'server' must not be null");
        Assert.notNull(host, "'host' must not be null");
        Assert.notNull(sslStores, "'sslStores' must not be null");

        SslContextFactory.Server sslContextFactory = createSslContextFactory(sslStores);
        HttpConfiguration httpConfiguration = createHttpConfiguration(trustForwardHeaders, true);
        HttpConnectionFactory http11 = new HttpConnectionFactory(httpConfiguration);

        ServerConnector connector = null;
        if (http2) {
            try {
                connector = Http2.createConnector(server, sslContextFactory, httpConfiguration, http11);
            } catch (IllegalStateException | LinkageError e) {
                // HTTP/2 is an extra: without it the server still has to start
                LOG.warn("HTTP/2 is not available, only HTTP/1.1 is offered on the secure connector. Jetty needs"
                             + " jetty-http2-server and an ALPN implementation (jetty-alpn-java-server) on the class"
                             + " path, including its META-INF/services entry. Cause: {}", e.toString());
            }
        }
        if (connector == null) {
            connector = new ServerConnector(server, sslContextFactory, http11);
        }
        initializeConnector(connector, host, port);
        return connector;
    }

    private static SslContextFactory.Server createSslContextFactory(SslStores sslStores) {
        SslContextFactory.Server sslContextFactory = new SslContextFactory.Server();
        if (sslStores.sslContext() != null) {
            sslContextFactory.setSslContext(sslStores.sslContext());
        } else {
            sslContextFactory.setKeyStorePath(sslStores.keystoreFile());

            if (sslStores.keystorePassword() != null) {
                sslContextFactory.setKeyStorePassword(sslStores.keystorePassword());
            }

            if (sslStores.certAlias() != null) {
                sslContextFactory.setCertAlias(sslStores.certAlias());
            }

            if (sslStores.trustStoreFile() != null) {
                sslContextFactory.setTrustStorePath(sslStores.trustStoreFile());
            }

            if (sslStores.trustStorePassword() != null) {
                sslContextFactory.setTrustStorePassword(sslStores.trustStorePassword());
            }
        }

        if (sslStores.needsClientCert()) {
            sslContextFactory.setNeedClientAuth(true);
            sslContextFactory.setWantClientAuth(true);
        }
        return sslContextFactory;
    }

    /**
     * The HTTP/2 part of the secure connector. In a class of its own, so that the HTTP/2 and ALPN classes of Jetty
     * are only loaded when HTTP/2 is used.
     */
    private static final class Http2 {

        private Http2() {
        }

        /**
         * @throws IllegalStateException if Jetty finds no ALPN implementation
         */
        static ServerConnector createConnector(Server server,
                                               SslContextFactory.Server sslContextFactory,
                                               HttpConfiguration httpConfiguration,
                                               HttpConnectionFactory http11) {
            // TLS -> ALPN -> HTTP/2 or HTTP/1.1. Clients that do not use ALPN get HTTP/1.1. TLS and ALPN are those of
            // the JDK, and so is the order of the cipher suites: the ones HTTP/2 forbids come last.
            ALPNServerConnectionFactory alpn = new ALPNServerConnectionFactory();
            alpn.setDefaultProtocol(http11.getProtocol());
            HTTP2ServerConnectionFactory h2 = new HTTP2ServerConnectionFactory(httpConfiguration);

            SslConnectionFactory tls = new SslConnectionFactory(sslContextFactory, alpn.getProtocol());
            return new ServerConnector(server, tls, alpn, h2, http11);
        }
    }

    private static void initializeConnector(ServerConnector connector, String host, int port) {
        // The idle timeout is the Jetty default (30 seconds): a connection without traffic does not hold on to
        // resources of the server for long.
        connector.setHost(host);
        connector.setPort(port);
    }

    private static HttpConfiguration createHttpConfiguration(boolean trustForwardHeaders, boolean secure) {
        HttpConfiguration httpConfig = new HttpConfiguration();
        httpConfig.setSecureScheme("https");
        // Do not tell clients which server, and which version of it, is running.
        httpConfig.setSendServerVersion(false);
        httpConfig.setSendXPoweredBy(false);
        if (secure) {
            // Gives the servlet layer the TLS information (secure flag, certificates) and, as is the Jetty default,
            // rejects requests whose host does not match the certificate that was served (SNI host check).
            httpConfig.addCustomizer(new SecureRequestCustomizer());
        }
        if (trustForwardHeaders) {
            httpConfig.addCustomizer(new ForwardedRequestCustomizer());
        }
        return httpConfig;
    }

}
