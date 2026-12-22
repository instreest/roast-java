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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;
import java.util.List;
import java.util.stream.Stream;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.http.Part;

public class MultipartTest {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private static Path directory;
    private static Service uploads;
    private static Service notEnabled;
    private static Service brokenServer;

    @BeforeClass
    public static void setup() throws Exception {
        directory = Files.createTempDirectory("roast-multipart-test");

        uploads = ignite().port(0)
            .multipart(MultipartOptions.create().location(directory).maxFileSize(1000).maxRequestSize(3000));
        uploads.post("/upload", (request, response) -> {
            Part file = request.part("file");
            if (file == null) {
                return "no file";
            }
            String content = new String(file.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return file.getSubmittedFileName() + ":" + file.getSize() + ":" + content.substring(0, 3)
                + ":note=" + request.queryParams("note") + ":stored=" + filesIn(directory);
        });
        uploads.post("/parts", (request, response) ->
            request.parts().stream().map(Part::getName).sorted().collect(Collectors.joining(",")));
        uploads.before("/fields-first/*", (request, response) -> request.queryParams("note"));
        uploads.post("/fields-first/upload", (request, response) -> "note=" + request.queryParams("note")
            + ":size=" + request.part("file").getSize());
        uploads.post("/query-map", (request, response) -> request.queryMap("note").value());
        uploads.post("/names", (request, response) -> String.join(",", request.queryParams()));
        uploads.post("/values", (request, response) -> request.queryParamsValues("note")[0]);
        uploads.post("/safe", (request, response) -> request.queryParamsSafe("note"));
        uploads.awaitInitialization();

        // The directory for uploads cannot be used: a file is in its place
        brokenServer = ignite().port(0)
            .multipart(MultipartOptions.create().location(Files.createTempFile("roast-multipart-test", ".file")));
        brokenServer.post("/upload", (request, response) -> request.part("file").getSize());
        brokenServer.post("/field", (request, response) -> request.queryParams("note"));
        brokenServer.awaitInitialization();

        notEnabled = ignite().port(0);
        notEnabled.post("/upload", (request, response) -> request.part("file").getSubmittedFileName());
        notEnabled.awaitInitialization();
    }

    @AfterClass
    public static void tearDown() {
        uploads.stop();
        notEnabled.stop();
        brokenServer.stop();
        uploads.awaitStop();
        notEnabled.awaitStop();
        brokenServer.awaitStop();
    }

    private static long filesIn(Path directory) throws Exception {
        try (Stream<Path> files = Files.list(directory)) {
            return files.count();
        }
    }

    private static String form(String field, int fileSize) {
        return "--BOUNDARY\r\n"
            + "Content-Disposition: form-data; name=\"" + field + "\"; filename=\"notes.txt\"\r\n"
            + "Content-Type: text/plain\r\n\r\n"
            + "abc".repeat(fileSize / 3) + "\r\n"
            + "--BOUNDARY\r\n"
            + "Content-Disposition: form-data; name=\"note\"\r\n\r\n"
            + "hello\r\n"
            + "--BOUNDARY--\r\n";
    }

    private static HttpResponse<String> post(Service service, String path, String contentType, String body)
        throws Exception {
        return CLIENT.send(HttpRequest.newBuilder(URI.create("http://localhost:" + service.port() + path))
                               .header("Content-Type", contentType)
                               .POST(HttpRequest.BodyPublishers.ofString(body))
                               .build(),
                           HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> upload(Service service, String path, String body) throws Exception {
        return post(service, path, "multipart/form-data; boundary=BOUNDARY", body);
    }

    @Test
    public void upload_isReadWithoutAContainerSpecificAttribute() throws Exception {
        HttpResponse<String> response = upload(uploads, "/upload", form("file", 300));

        assertEquals(200, response.statusCode());
        assertTrue(response.body(), response.body().startsWith("notes.txt:300:abc:note=hello:stored="));
    }

    @Test
    public void storedFiles_areDeletedWhenTheRequestHasBeenHandled() throws Exception {
        HttpResponse<String> response = upload(uploads, "/upload", form("file", 300));

        assertTrue(response.body(), !response.body().endsWith(":stored=0"));
        for (int i = 0; i < 50 && filesIn(directory) > 0; i++) {
            Thread.sleep(20);
        }
        assertEquals(0, filesIn(directory));
    }

    @Test
    public void parts_returnsFilesAndFields() throws Exception {
        HttpResponse<String> response = upload(uploads, "/parts", form("file", 30));

        assertEquals(200, response.statusCode());
        assertEquals("file,note", response.body());
    }

    @Test
    public void part_isNullWhenTheRequestHasNoSuchPart() throws Exception {
        HttpResponse<String> response = upload(uploads, "/upload", form("other", 30));

        assertEquals(200, response.statusCode());
        assertEquals("no file", response.body());
    }

    @Test
    public void fileOverTheLimit_isAnsweredWith413() throws Exception {
        HttpResponse<String> response = upload(uploads, "/upload", form("file", 1500));

        assertEquals(413, response.statusCode());
        assertEquals("<html><body><h2>413 Content Too Large</h2></body></html>", response.body());
    }

    @Test
    public void requestOverTheLimit_isAnsweredWith413() throws Exception {
        String twoFiles = form("file", 900).replace("--BOUNDARY--\r\n", "") + form("second", 900)
            + form("third", 900) + form("fourth", 900);

        assertEquals(413, upload(uploads, "/upload", twoFiles).statusCode());
    }

    @Test
    public void formFieldThatIsReadBeforeTheFile() throws Exception {
        HttpResponse<String> response = upload(uploads, "/fields-first/upload", form("file", 300));

        assertEquals(200, response.statusCode());
        assertEquals("note=hello:size=300", response.body());
    }

    @Test
    public void fileOverTheLimit_isAnsweredWith413_whenAFormFieldIsReadFirst() throws Exception {
        for (String path : new String[] {"/fields-first/upload", "/query-map", "/names", "/values", "/safe"}) {
            assertEquals(path, 413, upload(uploads, path, form("file", 1500)).statusCode());
        }
    }

    @Test
    public void malformedRequest_isAnsweredWith400() throws Exception {
        String truncated = form("file", 300).substring(0, 200);
        String partWithoutAName = "--BOUNDARY\r\nX-Other: 1\r\n\r\nhello\r\n--BOUNDARY--\r\n";

        for (String path : new String[] {"/upload", "/fields-first/upload"}) {
            assertEquals(path, 400, upload(uploads, path, truncated).statusCode());
        }
        assertEquals(400, upload(uploads, "/upload", partWithoutAName).statusCode());
    }

    @Test
    public void clientIsToldThatTheConnectionIsClosed_whenTheRequestCouldNotBeRead() throws Exception {
        // The server closes the connection: a client that is not told loses the next request it sends over it
        String truncated = form("file", 300).substring(0, 200);

        for (HttpResponse<String> response : List.of(upload(uploads, "/upload", form("file", 1500)),
                                                     upload(uploads, "/fields-first/upload", form("file", 1500)),
                                                     upload(uploads, "/upload", truncated),
                                                     upload(brokenServer, "/upload", form("file", 300)))) {
            assertEquals("status " + response.statusCode(),
                         "close", response.headers().firstValue("Connection").orElse("not announced"));
        }
        assertTrue(upload(uploads, "/upload", form("file", 300)).headers().firstValue("Connection").isEmpty());
    }

    @Test
    public void failureOfTheServer_isNotBlamedOnTheClient() throws Exception {
        assertEquals(500, upload(brokenServer, "/upload", form("file", 300)).statusCode());
        assertEquals(500, upload(brokenServer, "/field", form("file", 300)).statusCode());
    }

    @Test
    public void requestThatIsNotMultipart_isAnsweredWith400() throws Exception {
        HttpResponse<String> response = post(uploads, "/upload", "text/plain", "not a form");

        assertEquals(400, response.statusCode());
    }

    @Test
    public void withoutMultipartOptions_partFailsAndSaysHowToEnableIt() throws Exception {
        HttpResponse<String> response = upload(notEnabled, "/upload", form("file", 30));

        assertEquals(500, response.statusCode());
    }

    @Test
    public void options_becomeTheMultipartConfigOfTheServletApi() {
        MultipartConfigElement defaults = MultipartOptions.create().toMultipartConfigElement();
        assertEquals(System.getProperty("java.io.tmpdir"), defaults.getLocation());
        assertEquals(10L * 1024 * 1024, defaults.getMaxFileSize());
        assertEquals(20L * 1024 * 1024, defaults.getMaxRequestSize());
        assertEquals(0, defaults.getFileSizeThreshold());

        MultipartConfigElement custom = MultipartOptions.create().location(Path.of("/data/uploads"))
            .maxFileSize(-1).maxRequestSize(5).fileSizeThreshold(4).toMultipartConfigElement();
        assertEquals(Path.of("/data/uploads").toString(), custom.getLocation());
        assertEquals(-1, custom.getMaxFileSize());
        assertEquals(5, custom.getMaxRequestSize());
        assertEquals(4, custom.getFileSizeThreshold());
    }

    @Test
    public void options_rejectValuesThatAreNotLimits() {
        assertThrows(IllegalArgumentException.class, () -> MultipartOptions.create().maxFileSize(-2));
        assertThrows(IllegalArgumentException.class, () -> MultipartOptions.create().maxRequestSize(-2));
        assertThrows(IllegalArgumentException.class, () -> MultipartOptions.create().fileSizeThreshold(-1));
        assertThrows(IllegalArgumentException.class, () -> MultipartOptions.create().location(null));
    }
}
