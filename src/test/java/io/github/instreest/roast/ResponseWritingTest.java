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

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * The body of a response is not flushed before it is complete: the server sends it with its length, not in chunks.
 */
public class ResponseWritingTest {

    private static final String LONG_BODY = "0123456789".repeat(20_000);

    private static Service service;
    private static final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @BeforeClass
    public static void setup() {
        service = ignite().port(0);
        service.get("/hello", (request, response) -> "Hello World!");
        service.get("/bytes", (request, response) -> "Hello bytes!".getBytes(StandardCharsets.UTF_8));
        service.get("/stream", (request, response) ->
            new ByteArrayInputStream("Hello stream!".getBytes(StandardCharsets.UTF_8)));
        service.get("/long", (request, response) -> LONG_BODY);
        service.get("/zipped", (request, response) -> {
            response.header("Content-Encoding", "gzip");
            return LONG_BODY;
        });
        service.get("/halt", (request, response) -> {
            throw service.halt(409, "Halted");
        });
        service.awaitInitialization();
    }

    @AfterClass
    public static void tearDown() {
        service.stop();
        service.awaitStop();
    }

    private static HttpResponse<byte[]> get(String path, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + service.port() + path));
        if (headers.length > 0) {
            request.headers(headers);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static void assertSentWithItsLength(HttpResponse<byte[]> response) {
        Assert.assertEquals(String.valueOf(response.body().length),
                            response.headers().firstValue("Content-Length").orElse("no Content-Length"));
        Assert.assertTrue(response.headers().firstValue("Transfer-Encoding").isEmpty());
    }

    @Test
    public void bodyOfARoute_isSentWithItsLength() throws Exception {
        for (String[] expected : new String[][] {
            {"/hello", "Hello World!"}, {"/bytes", "Hello bytes!"}, {"/stream", "Hello stream!"}}) {

            HttpResponse<byte[]> response = get(expected[0]);

            Assert.assertEquals(200, response.statusCode());
            Assert.assertEquals(expected[1], new String(response.body(), StandardCharsets.UTF_8));
            assertSentWithItsLength(response);
        }
    }

    @Test
    public void bodyOfAHaltAndOfNotFound_isSentWithItsLength() throws Exception {
        HttpResponse<byte[]> halted = get("/halt");
        Assert.assertEquals(409, halted.statusCode());
        Assert.assertEquals("Halted", new String(halted.body(), StandardCharsets.UTF_8));
        assertSentWithItsLength(halted);

        HttpResponse<byte[]> notFound = get("/nothing");
        Assert.assertEquals(404, notFound.statusCode());
        Assert.assertEquals(CustomErrorPages.NOT_FOUND, new String(notFound.body(), StandardCharsets.UTF_8));
        assertSentWithItsLength(notFound);
    }

    @Test
    public void bodyThatIsLargerThanTheBufferOfTheServer_isComplete() throws Exception {
        HttpResponse<byte[]> response = get("/long");

        Assert.assertEquals(200, response.statusCode());
        Assert.assertEquals(LONG_BODY, new String(response.body(), StandardCharsets.UTF_8));
    }

    @Test
    public void zippedBody_isCompleteAndSentWithItsLength() throws Exception {
        HttpResponse<byte[]> response = get("/zipped", "Accept-Encoding", "gzip");

        Assert.assertEquals(200, response.statusCode());
        Assert.assertEquals("gzip", response.headers().firstValue("Content-Encoding").orElse(null));
        try (GZIPInputStream unzipped = new GZIPInputStream(new ByteArrayInputStream(response.body()))) {
            Assert.assertEquals(LONG_BODY, new String(unzipped.readAllBytes(), StandardCharsets.UTF_8));
        }
        assertSentWithItsLength(response);
    }

    @Test
    public void bodyIsNotZipped_whenTheClientDoesNotAcceptIt() throws Exception {
        HttpResponse<byte[]> response = get("/zipped");

        Assert.assertEquals(LONG_BODY, new String(response.body(), StandardCharsets.UTF_8));
    }

    @Test
    public void methodOfARequest_isFoundInAnyCase() throws Exception {
        HttpResponse<byte[]> response = get("/hello", "X-HTTP-Method-Override", "Get");

        Assert.assertEquals(200, response.statusCode());
        Assert.assertEquals("Hello World!", new String(response.body(), StandardCharsets.UTF_8));
    }
}
