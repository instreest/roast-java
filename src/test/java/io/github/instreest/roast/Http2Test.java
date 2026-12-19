/*
 * This file was added by the roast-java fork of Spark (https://github.com/perwendel/spark) in 2026.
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

import static io.github.instreest.roast.Service.ignite;

import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.cert.X509Certificate;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import io.github.instreest.roast.util.HttpTestUtil;

public class Http2Test {

    private Service service;

    @After
    public void tearDown() {
        if (service != null) {
            service.stop();
            service.awaitStop();
        }
    }

    /**
     * @return the response to a request of a client that prefers HTTP/2 and falls back to HTTP/1.1
     */
    private HttpResponse<String> get(Service service, boolean secure) throws Exception {
        service.port(0);
        if (secure) {
            service.secure(HttpTestUtil.getKeyStoreLocation(), HttpTestUtil.getKeystorePassword(), null, null);
        }
        service.get("/hello", (request, response) -> "Hello " + request.protocol());
        service.awaitInitialization();

        HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .sslContext(trustAll())
            .build();
        URI uri = URI.create((secure ? "https" : "http") + "://localhost:" + service.port() + "/hello");
        return client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    public void http2IsUsed_onASecureConnection_byDefault() throws Exception {
        service = ignite();

        HttpResponse<String> response = get(service, true);

        Assert.assertEquals(200, response.statusCode());
        Assert.assertEquals(HttpClient.Version.HTTP_2, response.version());
        Assert.assertEquals("Hello HTTP/2.0", response.body());
    }

    @Test
    public void http11IsUsed_onASecureConnection_whenHttp2IsDisabled() throws Exception {
        service = ignite().http2(false);

        HttpResponse<String> response = get(service, true);

        Assert.assertEquals(200, response.statusCode());
        Assert.assertEquals(HttpClient.Version.HTTP_1_1, response.version());
        Assert.assertEquals("Hello HTTP/1.1", response.body());
    }

    @Test
    public void http11IsUsed_onAPlainConnection() throws Exception {
        service = ignite();

        HttpResponse<String> response = get(service, false);

        Assert.assertEquals(200, response.statusCode());
        Assert.assertEquals(HttpClient.Version.HTTP_1_1, response.version());
        Assert.assertEquals("Hello HTTP/1.1", response.body());
    }

    /**
     * The certificate of the test key store is self-signed.
     */
    private static SSLContext trustAll() throws Exception {
        TrustManager trustAll = new X509ExtendedTrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket) {
            }

            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine) {
            }

            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(null, new TrustManager[] {trustAll}, null);
        return sslContext;
    }
}
