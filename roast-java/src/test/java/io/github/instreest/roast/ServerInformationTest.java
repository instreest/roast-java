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
import java.nio.charset.StandardCharsets;

import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Responses must not tell which server, and which version of it, is running: not in a header and not in the error
 * pages that are written for requests that never reach a route.
 */
public class ServerInformationTest {

    private static Service service;

    @BeforeClass
    public static void setup() {
        service = ignite().port(0);
        service.get("/hello", (request, response) -> "Hello World!");
        service.awaitInitialization();
    }

    @AfterClass
    public static void tearDown() {
        service.stop();
        service.awaitStop();
    }

    private static String send(String request) throws Exception {
        try (Socket socket = new Socket("localhost", service.port())) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(request.getBytes(StandardCharsets.ISO_8859_1));
            socket.getOutputStream().flush();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void assertDoesNotRevealTheServer(String response) {
        String lowerCase = response.toLowerCase();
        Assert.assertFalse(response, lowerCase.contains("jetty"));
        Assert.assertFalse(response, lowerCase.contains("\r\nserver:"));
        Assert.assertFalse(response, lowerCase.contains("x-powered-by"));
    }

    @Test
    public void noServerHeader_onAResponseOfARoute() throws Exception {
        String response = send("GET /hello HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n");

        Assert.assertTrue(response, response.startsWith("HTTP/1.1 200"));
        Assert.assertTrue(response, response.endsWith("Hello World!"));
        assertDoesNotRevealTheServer(response);
    }

    @Test
    public void notFound_hasTheDefaultErrorPage() throws Exception {
        String response = send("GET /nothing HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n");

        Assert.assertTrue(response, response.startsWith("HTTP/1.1 404"));
        Assert.assertTrue(response, response.endsWith(CustomErrorPages.NOT_FOUND));
        assertDoesNotRevealTheServer(response);
    }

    @Test
    public void ambiguousPath_isAnsweredWithAPlainErrorPage() throws Exception {
        String response = send("GET /a%2Fb HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n");

        Assert.assertTrue(response, response.startsWith("HTTP/1.1 400"));
        Assert.assertTrue(response, response.endsWith("<html><body><h2>400 Bad Request</h2></body></html>"));
        assertDoesNotRevealTheServer(response);
    }

    @Test
    public void malformedRequest_isAnsweredWithAPlainErrorPage() throws Exception {
        String response = send("NOT HTTP AT ALL\r\n\r\n");

        Assert.assertTrue(response, response.startsWith("HTTP/1.1 400"));
        Assert.assertTrue(response, response.endsWith("<html><body><h2>400 Bad Request</h2></body></html>"));
        assertDoesNotRevealTheServer(response);
    }

    @Test
    public void unsupportedHttpVersion_isAnsweredWithAPlainErrorPage() throws Exception {
        String response = send("GET /hello HTTP/9.9\r\nHost: localhost\r\n\r\n");

        Assert.assertTrue(response, response.startsWith("HTTP/1.1 505"));
        Assert.assertTrue(response, response.endsWith("<html><body><h2>505 HTTP Version Not Supported</h2></body></html>"));
        assertDoesNotRevealTheServer(response);
    }
}
