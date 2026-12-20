/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.embeddedserver.jetty;

import java.io.IOException;
import java.net.URL;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

import org.eclipse.jetty.server.ConnectionFactory;
import org.eclipse.jetty.server.ForwardedRequestCustomizer;
import org.eclipse.jetty.server.HttpConfiguration;
import org.eclipse.jetty.server.HttpConnectionFactory;
import org.eclipse.jetty.server.SecureRequestCustomizer;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.SslConnectionFactory;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.junit.Test;
import io.github.instreest.roast.ssl.SslStores;

import static org.junit.Assert.*;

public class SocketConnectorFactoryTest {

    @Test
    public void testCreateSocketConnector_whenServerIsNull_thenThrowException() {

        try {
            SocketConnectorFactory.createSocketConnector(null, "host", 80, true);
            fail("SocketConnector creation should have thrown an IllegalArgumentException");
        } catch(IllegalArgumentException ex) {
            assertEquals("'server' must not be null", ex.getMessage());
        }
    }


    @Test
    public void testCreateSocketConnector_whenHostIsNull_thenThrowException() {

        Server server = new Server();

        try {
            SocketConnectorFactory.createSocketConnector(server, null, 80, true);
            fail("SocketConnector creation should have thrown an IllegalArgumentException");
        } catch(IllegalArgumentException ex) {
            assertEquals("'host' must not be null", ex.getMessage());
        }
    }

    @Test
    public void testCreateSocketConnector() {

        final String host = "localhost";
        final int port = 8888;

        Server server = new Server();
        ServerConnector serverConnector = SocketConnectorFactory.createSocketConnector(server, "localhost", 8888, true);

        String internalHost = serverConnector.getHost();
        int internalPort = serverConnector.getPort();
        Server internalServerConnector = serverConnector.getServer();

        assertEquals("Server Connector Host should be set to the specified server", host, internalHost);
        assertEquals("Server Connector Port should be set to the specified port", port, internalPort);
        assertEquals("Server Connector Server should be set to the specified server", internalServerConnector, server);
    }

    @Test
    public void testCreateSecureSocketConnector_whenServerIsNull() {

        try {
            SocketConnectorFactory.createSecureSocketConnector(null, "localhost", 80, null, true, true);
            fail("SocketConnector creation should have thrown an IllegalArgumentException");
        } catch(IllegalArgumentException ex) {
            assertEquals("'server' must not be null", ex.getMessage());
        }
    }

    @Test
    public void testCreateSecureSocketConnector_whenHostIsNull() {

        Server server = new Server();

        try {
            SocketConnectorFactory.createSecureSocketConnector(server, null, 80, null, true, true);
            fail("SocketConnector creation should have thrown an IllegalArgumentException");
        } catch(IllegalArgumentException ex) {
            assertEquals("'host' must not be null", ex.getMessage());
        }
    }

    @Test
    public void testCreateSecureSocketConnector_whenSslStoresIsNull() {

        Server server = new Server();

        try {
            SocketConnectorFactory.createSecureSocketConnector(server, "localhost", 80, null, true, true);
            fail("SocketConnector creation should have thrown an IllegalArgumentException");
        } catch(IllegalArgumentException ex) {
            assertEquals("'sslStores' must not be null", ex.getMessage());
        }
    }


    @Test
    public void testCreateSecureSocketConnector() throws  Exception {

        final String host = "localhost";
        final int port = 8888;

        // Jetty 12 requires the key/trust store files to exist
        final String keystoreFile = "keystore.jks";
        final String keystorePassword = "keystorePassword";
        final String truststoreFile = "keystore.jks";
        final String trustStorePassword = "trustStorePassword";

        SslStores sslStores = SslStores.create("./src/test/resources/" + keystoreFile, keystorePassword,
                                               "./src/test/resources/" + truststoreFile, trustStorePassword);

        Server server = new Server();

        ServerConnector serverConnector = SocketConnectorFactory.createSecureSocketConnector(server, host, port, sslStores, true, true);

        String internalHost = serverConnector.getHost();
        int internalPort = serverConnector.getPort();

        assertEquals("Server Connector Host should be set to the specified server", host, internalHost);
        assertEquals("Server Connector Port should be set to the specified port", port, internalPort);

        ConnectionFactory sslFactory = serverConnector.getConnectionFactory("ssl");

        assertTrue("Should return true because factory for SSL should have been set", sslFactory != null);

        SslConnectionFactory sslConnectionFactory = (SslConnectionFactory) sslFactory;
        SslContextFactory sslContextFactory = sslConnectionFactory.getSslContextFactory();

        assertTrue("Should return the Keystore file specified",
                sslContextFactory.getKeyStorePath().endsWith(keystoreFile));

        assertTrue("Should return the Truststore file specified",
                sslContextFactory.getTrustStorePath().endsWith(truststoreFile));


        SecureRequestCustomizer secureRequestCustomizer = serverConnector.getConnectionFactory(HttpConnectionFactory.class)
            .getHttpConfiguration().getCustomizer(SecureRequestCustomizer.class);
        assertNotNull("Should have a SecureRequestCustomizer because the connector is secure", secureRequestCustomizer);
        assertTrue("Should check that the request host matches the served certificate",
                   secureRequestCustomizer.isSniHostCheck());
    }

    @Test
    public void testCreateSecureSocketConnector_offersHttp2AndHttp11() {
        ServerConnector serverConnector = SocketConnectorFactory.createSecureSocketConnector(
            new Server(), "localhost", 8888, sslStores(), false, true);

        assertEquals(List.of("ssl", "alpn", "h2", "http/1.1"), serverConnector.getProtocols());
    }

    @Test
    public void testCreateSecureSocketConnector_withoutHttp2() {
        ServerConnector serverConnector = SocketConnectorFactory.createSecureSocketConnector(
            new Server(), "localhost", 8888, sslStores(), false, false);

        assertEquals(List.of("ssl", "http/1.1"), serverConnector.getProtocols());
    }

    @Test
    public void testCreateSecureSocketConnector_withoutAnAlpnImplementation_offersHttp11() {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        // Jetty finds its ALPN implementation with the ServiceLoader: hide the entries, as a jar without
        // META-INF/services (e.g. a carelessly shaded one) or a missing jetty-alpn-java-server does
        thread.setContextClassLoader(new ClassLoader(original) {
            @Override
            public Enumeration<URL> getResources(String name) throws IOException {
                if (name.startsWith("META-INF/services/org.eclipse.jetty.io.ssl.ALPNProcessor")) {
                    return Collections.emptyEnumeration();
                }
                return super.getResources(name);
            }
        });
        try {
            ServerConnector serverConnector = SocketConnectorFactory.createSecureSocketConnector(
                new Server(), "localhost", 8888, sslStores(), false, true);

            assertEquals(List.of("ssl", "http/1.1"), serverConnector.getProtocols());
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    @Test
    public void testConnectors_doNotRevealTheServer() {
        HttpConfiguration plain = httpConfiguration(
            SocketConnectorFactory.createSocketConnector(new Server(), "localhost", 8888, false));
        HttpConfiguration secure = httpConfiguration(
            SocketConnectorFactory.createSecureSocketConnector(new Server(), "localhost", 8888, sslStores(), false, true));

        assertFalse(plain.getSendServerVersion());
        assertFalse(plain.getSendXPoweredBy());
        assertFalse(secure.getSendServerVersion());
        assertFalse(secure.getSendXPoweredBy());
    }

    @Test
    public void testConnectors_trustForwardedHeadersOnlyWhenAsked() {
        HttpConfiguration untrusted = httpConfiguration(
            SocketConnectorFactory.createSocketConnector(new Server(), "localhost", 8888, false));
        HttpConfiguration trusted = httpConfiguration(
            SocketConnectorFactory.createSocketConnector(new Server(), "localhost", 8888, true));

        assertNull(untrusted.getCustomizer(ForwardedRequestCustomizer.class));
        assertNotNull(trusted.getCustomizer(ForwardedRequestCustomizer.class));
    }

    @Test
    public void testConnectors_useTheDefaultIdleTimeoutOfJetty() {
        ServerConnector serverConnector = SocketConnectorFactory.createSocketConnector(new Server(), "localhost", 8888, false);

        assertEquals(30000, serverConnector.getIdleTimeout());
    }

    private static HttpConfiguration httpConfiguration(ServerConnector connector) {
        return connector.getConnectionFactory(HttpConnectionFactory.class).getHttpConfiguration();
    }

    private static SslStores sslStores() {
        return SslStores.create("./src/test/resources/keystore.jks", "password", null, null);
    }

}
