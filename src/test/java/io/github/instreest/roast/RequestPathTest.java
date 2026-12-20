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

import static io.github.instreest.roast.Service.ignite;

import java.net.Socket;
import java.nio.charset.StandardCharsets;

import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * A request can spell the same path in several ways. Filters and routes have to see the same path for all of them,
 * otherwise a filter that protects a path is skipped while a route with a wildcard still answers. The requests are
 * written to a socket, because an HTTP client would tidy the paths up before sending them.
 */
public class RequestPathTest {

    private static Service service;

    @BeforeClass
    public static void setup() {
        service = ignite().port(0);
        service.before("/protected/*", (request, response) -> service.halt(401, "DENIED"));
        service.before("/files/private/*", (request, response) -> service.halt(401, "DENIED"));
        service.get("/files/*", (request, response) -> "file=" + request.splat()[0]);
        service.get("/:section/secret", (request, response) -> "secret of " + request.params(":section"));
        service.get("/*", (request, response) -> "other=" + request.pathInfo());
        service.awaitInitialization();
    }

    @AfterClass
    public static void tearDown() {
        service.stop();
        service.awaitStop();
    }

    private static String get(String path) throws Exception {
        try (Socket socket = new Socket("localhost", service.port())) {
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n")
                                               .getBytes(StandardCharsets.ISO_8859_1));
            socket.getOutputStream().flush();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void assertDenied(String path) throws Exception {
        String response = get(path);
        Assert.assertTrue(path + " -> " + response, response.startsWith("HTTP/1.1 401"));
        Assert.assertTrue(path + " -> " + response, response.endsWith("DENIED"));
    }

    private static void assertAnswer(String expectedBody, String path) throws Exception {
        String response = get(path);
        Assert.assertTrue(path + " -> " + response, response.startsWith("HTTP/1.1 200"));
        Assert.assertTrue(path + " -> " + response, response.endsWith("\r\n\r\n" + expectedBody));
    }

    @Test
    public void filterIsNotSkipped_forThePathAsItIsDeclared() throws Exception {
        assertDenied("/protected/secret");
        assertDenied("/files/private/doc");
    }

    @Test
    public void filterIsNotSkipped_whenACharacterOfItsPathIsEncoded() throws Exception {
        assertDenied("/prot%65cted/secret");
        assertDenied("/files/%70rivate/doc");
    }

    @Test
    public void filterIsNotSkipped_whenItsPathCarriesAPathParameter() throws Exception {
        assertDenied("/protected;v=1/secret");
        assertDenied("/files/private;v=1/doc");
    }

    @Test
    public void filterIsNotSkipped_whenThePathHasDotSegments() throws Exception {
        assertDenied("/./protected/secret");
        assertDenied("/x/../protected/secret");
        assertDenied("/protected/x/../secret");
        assertDenied("/files/x/../private/doc");
        assertDenied("/files/public/../private/doc");
    }

    @Test
    public void routesSeeThePathWithoutDotSegments() throws Exception {
        assertAnswer("file=a/b", "/files/a/./b");
        assertAnswer("file=b", "/files/a/../b");
        assertAnswer("other=/elsewhere", "/files/../elsewhere");
        assertAnswer("secret of open", "/x/../open/secret");
    }

    @Test
    public void routesStillAnswerOtherPaths() throws Exception {
        assertAnswer("secret of open", "/open/secret");
        assertAnswer("file=public/a.b/.hidden", "/files/public/a.b/.hidden");
        assertAnswer("other=/elsewhere", "/elsewhere");
    }
}
