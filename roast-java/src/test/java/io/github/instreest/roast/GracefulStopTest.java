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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.Assert;
import org.junit.Test;

public class GracefulStopTest {

    private static final long SLOW_MILLIS = 1500;

    /**
     * Starts a request that takes a while and stops the service while the request is being handled.
     *
     * @return the response of the request
     */
    private static CompletableFuture<HttpResponse<String>> stopWhileARequestIsHandled(Service service) throws Exception {
        CountDownLatch handling = new CountDownLatch(1);

        service.port(0);
        service.get("/slow", (request, response) -> {
            handling.countDown();
            Thread.sleep(SLOW_MILLIS);
            return "done";
        });
        service.awaitInitialization();

        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + service.port() + "/slow")).build();
        CompletableFuture<HttpResponse<String>> response =
            HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString());

        Assert.assertTrue("the request should have reached the route", handling.await(10, TimeUnit.SECONDS));
        service.stop();
        service.awaitStop();
        return response;
    }

    @Test
    public void stop_letsARequestThatIsBeingHandledComplete_byDefault() throws Exception {
        HttpResponse<String> response = stopWhileARequestIsHandled(ignite()).get(10, TimeUnit.SECONDS);

        Assert.assertEquals(200, response.statusCode());
        Assert.assertEquals("done", response.body());
    }

    @Test
    public void stop_abortsARequestThatTakesLongerThanTheStopTimeout() throws Exception {
        long start = System.nanoTime();
        CompletableFuture<HttpResponse<String>> response =
            stopWhileARequestIsHandled(ignite().stopTimeout(Duration.ofMillis(100)));
        long stopMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        Assert.assertTrue("stop should not have waited for the request: " + stopMillis + " ms", stopMillis < SLOW_MILLIS);
        assertNotAnswered(response);
    }

    @Test
    public void stop_doesNotWait_whenTheStopTimeoutIsZero() throws Exception {
        long start = System.nanoTime();
        CompletableFuture<HttpResponse<String>> response = stopWhileARequestIsHandled(ignite().stopTimeout(Duration.ZERO));
        long stopMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        Assert.assertTrue("stop should not have waited for the request: " + stopMillis + " ms", stopMillis < SLOW_MILLIS);
        assertNotAnswered(response);
    }

    private static void assertNotAnswered(CompletableFuture<HttpResponse<String>> response) throws Exception {
        try {
            HttpResponse<String> answered = response.get(10, TimeUnit.SECONDS);
            Assert.assertNotEquals("the request should have been aborted", "done", answered.body());
        } catch (java.util.concurrent.ExecutionException expected) {
            // the connection was closed
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void stopTimeout_mustNotBeNegative() {
        ignite().stopTimeout(Duration.ofSeconds(-1));
    }

    @Test(expected = IllegalStateException.class)
    public void stopTimeout_cannotBeChangedAfterInitialization() {
        Service service = ignite().port(0);
        try {
            service.get("/hello", (request, response) -> "Hello World!");
            service.awaitInitialization();

            service.stopTimeout(Duration.ofSeconds(1));
        } finally {
            service.stop();
            service.awaitStop();
        }
    }
}
