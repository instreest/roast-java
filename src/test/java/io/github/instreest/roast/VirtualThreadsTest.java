/*
 * This file was added by the roast-web fork of Spark (https://github.com/perwendel/spark) in 2026.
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

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import io.github.instreest.roast.util.SparkTestUtil;

public class VirtualThreadsTest {

    private Service service;

    @After
    public void tearDown() {
        if (service != null) {
            service.stop();
            service.awaitStop();
        }
    }

    private String isVirtual(Service service) throws Exception {
        service.port(0);
        service.get("/virtual", (q, a) -> String.valueOf(Thread.currentThread().isVirtual()));
        service.awaitInitialization();

        SparkTestUtil.UrlResponse response = new SparkTestUtil(service.port()).doMethod("GET", "/virtual", null);
        Assert.assertEquals(200, response.status);
        return response.body;
    }

    @Test
    public void requestsAreHandledOnVirtualThreads_byDefault() throws Exception {
        service = ignite();

        Assert.assertEquals("true", isVirtual(service));
    }

    @Test
    public void requestsAreHandledOnVirtualThreads_withConfiguredThreadPool() throws Exception {
        service = ignite().threadPool(20, 8, 10000);

        Assert.assertEquals("true", isVirtual(service));
    }

    @Test
    public void requestsAreHandledOnPlatformThreads_whenDisabled() throws Exception {
        service = ignite().virtualThreads(false);

        Assert.assertEquals("false", isVirtual(service));
    }

    @Test(expected = IllegalStateException.class)
    public void virtualThreads_cannotBeChangedAfterInitialization() throws Exception {
        service = ignite();
        isVirtual(service);

        service.virtualThreads(false);
    }
}
