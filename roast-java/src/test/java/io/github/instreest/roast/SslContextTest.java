/*
 * Copyright 2026 - roast-java contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.instreest.roast;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.List;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

import org.eclipse.jetty.http2.HTTP2Cipher;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.SslConnectionFactory;
import org.junit.After;
import org.junit.Test;

import io.github.instreest.roast.embeddedserver.jetty.SocketConnectorFactory;
import io.github.instreest.roast.ssl.SslStores;
import io.github.instreest.roast.util.HttpTestUtil;

import static io.github.instreest.roast.Service.ignite;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Secure connections with an SSLContext of the JDK.
 */
public class SslContextTest {

    private Service service;

    @After
    public void tearDown() {
        if (service != null) {
            service.stop();
            service.awaitStop();
        }
    }

    /**
     * @return a context that trusts the certificate of the test key store, and presents it if asked to
     */
    private static SSLContext sslContext(boolean withKey) throws Exception {
        char[] password = HttpTestUtil.getKeystorePassword().toCharArray();
        KeyStore keyStore = KeyStore.getInstance(new File(HttpTestUtil.getKeyStoreLocation()), password);
        KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(keyStore, password);
        KeyStore trusted = KeyStore.getInstance(KeyStore.getDefaultType());
        trusted.load(null, null);
        trusted.setCertificateEntry("test", keyStore.getCertificate(keyStore.aliases().nextElement()));
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(trusted);

        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(withKey ? keys.getKeyManagers() : null, trust.getTrustManagers(), null);
        return sslContext;
    }

    private void start(boolean needsClientCert) throws Exception {
        service = ignite().port(0).secure(sslContext(true), needsClientCert);
        service.get("/hello", (request, response) -> "Hello " + request.protocol());
        service.awaitInitialization();
    }

    private HttpResponse<String> get(boolean withClientCertificate) throws Exception {
        try (HttpClient client = HttpClient.newBuilder().sslContext(sslContext(withClientCertificate)).build()) {
            return client.send(
                HttpRequest.newBuilder(URI.create("https://localhost:" + service.port() + "/hello")).build(),
                HttpResponse.BodyHandlers.ofString());
        }
    }

    @Test
    public void contextIsUsed_alsoForHttp2() throws Exception {
        start(false);

        assertEquals("Hello HTTP/2.0", get(false).body());
    }

    @Test
    public void clientCertificate_isRequiredWhenAskedFor() throws Exception {
        start(true);

        assertEquals("Hello HTTP/2.0", get(true).body());
        assertThrows(java.io.IOException.class, () -> get(false));
    }

    @Test
    public void hostThatTheCertificateDoesNotCover_isRejected() throws Exception {
        start(false);

        assertTrue(statusLine("localhost").startsWith("HTTP/1.1 200"));
        assertTrue(statusLine("other.example").startsWith("HTTP/1.1 400"));
    }

    private String statusLine(String host) throws Exception {
        try (SSLSocket socket =
                 (SSLSocket) sslContext(false).getSocketFactory().createSocket("localhost", service.port())) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(
                ("GET /hello HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines().findFirst().orElse("");
        }
    }

    /**
     * The order is the one of the JDK. A client may only support suites that HTTP/2 forbids, but they must not be
     * chosen if there is another one.
     */
    @Test
    public void cipherSuitesThatHttp2Forbids_areTheLastChoice() throws Exception {
        ServerConnector connector = SocketConnectorFactory.createSecureSocketConnector(
            new Server(), "localhost", 0, SslStores.create(sslContext(true), false), false, true);
        var sslContextFactory = connector.getConnectionFactory(SslConnectionFactory.class).getSslContextFactory();
        sslContextFactory.start();
        try {
            SSLEngine engine = sslContextFactory.newSSLEngine();
            List<Boolean> forbidden =
                Arrays.stream(engine.getEnabledCipherSuites()).map(HTTP2Cipher::isBlackListCipher).toList();

            assertTrue(engine.getSSLParameters().getUseCipherSuitesOrder());
            assertTrue(forbidden.contains(false));
            assertEquals(forbidden.stream().sorted().toList(), forbidden);
        } finally {
            sslContextFactory.stop();
        }
    }

    @Test
    public void contextIsMandatory() {
        assertThrows(NullPointerException.class, () -> ignite().secure((SSLContext) null));
    }
}
