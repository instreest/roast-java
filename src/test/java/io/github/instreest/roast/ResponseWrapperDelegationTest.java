/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast;

import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;
import io.github.instreest.roast.util.HttpTestUtil;
import io.github.instreest.roast.util.HttpTestUtil.UrlResponse;

import java.io.IOException;

import static io.github.instreest.roast.Roast.*;

public class ResponseWrapperDelegationTest {

    static HttpTestUtil testUtil;

    @AfterClass
    public static void tearDown() {
        Roast.stop();
    }

    @BeforeClass
    public static void setup() throws IOException {
        testUtil = new HttpTestUtil(4567);

        get("/204", (q, a) -> {
            a.status(204);
            return "";
        });

        after("/204", (q, a) -> {
            if (a.status() == 204) {
                a.status(200);
                a.body("ok");
            }
        });

        get("/json", (q, a) -> {
            a.type("application/json");
            return "{\"status\": \"ok\"}";
        });

        after("/json", (q, a) -> {
            if ("application/json".equalsIgnoreCase(a.type())) {
                a.type("text/plain");
            }
        });

        get("/headers", (q, a) -> {
            a.header("X-Int", 3);
            a.header("X-Instant", java.time.Instant.ofEpochSecond(0));
            a.header("X-Date", new java.util.Date(0));
            return "";
        });

        exception(Exception.class, (exception, q, a) -> {
            exception.printStackTrace();
        });

        Roast.awaitInitialization();
    }

    @Test
    public void filters_can_detect_response_status() throws Exception {
        UrlResponse response = testUtil.get("/204");
        Assert.assertEquals(200, response.status);
        Assert.assertEquals("ok", response.body);
    }

    @Test
    public void filters_can_detect_content_type() throws Exception {
        UrlResponse response = testUtil.get("/json");
        Assert.assertEquals(200, response.status);
        Assert.assertEquals("{\"status\": \"ok\"}", response.body);
        Assert.assertEquals("text/plain", response.headers.get("Content-Type"));
    }

    @Test
    public void headers_that_are_not_strings_reach_the_response() throws Exception {
        UrlResponse response = testUtil.get("/headers");
        Assert.assertEquals(200, response.status);
        Assert.assertEquals("3", response.headers.get("X-Int"));
        Assert.assertEquals("Thu, 01 Jan 1970 00:00:00 GMT", response.headers.get("X-Instant"));
        Assert.assertEquals("Thu, 01 Jan 1970 00:00:00 GMT", response.headers.get("X-Date"));
    }
}
