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

import java.util.Map;

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import io.github.instreest.roast.util.HttpTestUtil;

public class ForwardedHeadersTest {

    private static final Map<String, String> FORWARDED = Map.of(
        "X-Forwarded-For", "203.0.113.7",
        "X-Forwarded-Proto", "https",
        "X-Forwarded-Host", "example.org");

    private Service service;

    @After
    public void tearDown() {
        if (service != null) {
            service.stop();
            service.awaitStop();
        }
    }

    private String requestSeenByTheApplication(Service service) throws Exception {
        service.port(0);
        service.get("/seen", (request, response) -> {
            // a session cookie is marked as secure when the request is considered to be secure
            request.session(true);
            return request.ip() + " " + request.scheme() + " " + request.host();
        });
        service.awaitInitialization();

        HttpTestUtil.UrlResponse response =
            new HttpTestUtil(service.port()).doMethod("GET", "/seen", null, false, "text/html", FORWARDED);
        Assert.assertEquals(200, response.status);
        return response.body + " " + response.headers.get("Set-Cookie");
    }

    @Test
    public void forwardedHeadersAreIgnored_byDefault() throws Exception {
        service = ignite();

        String seen = requestSeenByTheApplication(service);

        Assert.assertFalse(seen, seen.contains("203.0.113.7"));
        Assert.assertFalse(seen, seen.contains("example.org"));
        Assert.assertTrue(seen, seen.contains(" http "));
        Assert.assertFalse(seen, seen.contains("Secure"));
    }

    @Test
    public void forwardedHeadersAreIgnored_whenUntrusted() throws Exception {
        service = ignite().untrustForwardHeaders();

        String seen = requestSeenByTheApplication(service);

        Assert.assertFalse(seen, seen.contains("203.0.113.7"));
    }

    @Test
    public void forwardedHeadersAreUsed_whenTrusted() throws Exception {
        service = ignite().trustForwardHeaders();

        String seen = requestSeenByTheApplication(service);

        Assert.assertTrue(seen, seen.startsWith("203.0.113.7 https example.org"));
        Assert.assertTrue(seen, seen.contains("Secure"));
    }
}
