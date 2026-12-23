/*
 * Copyright 2016 - Per Wendel
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.route;

import org.junit.Assert;
import org.junit.Test;

/**
 * Test the HttpMethod.
 */
public class HttpMethodTest {

    @Test
    public void testSupportedHttpMethod() {
        HttpMethod get = HttpMethod.get;
        HttpMethod method = HttpMethod.get(get.name());

        Assert.assertEquals(get, method);
    }

    @Test
    public void testNotSupportedHttpMethod() {
        HttpMethod method = HttpMethod.get("lock");

        Assert.assertEquals(HttpMethod.unsupported, method);
    }

    @Test
    public void testMethodOfARequest_inAnyCase() {
        Assert.assertEquals(HttpMethod.get, HttpMethod.ofRequest("GET"));
        Assert.assertEquals(HttpMethod.options, HttpMethod.ofRequest("options"));
        Assert.assertEquals(HttpMethod.delete, HttpMethod.ofRequest("Delete"));
        Assert.assertEquals(HttpMethod.unsupported, HttpMethod.ofRequest("LOCK"));
    }

    @Test
    public void testMethodOfARequest_doesNotDependOnTheLanguageOfTheJvm() {
        java.util.Locale language = java.util.Locale.getDefault();
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"));
        try {
            Assert.assertEquals(HttpMethod.options, HttpMethod.ofRequest("Options"));
        } finally {
            java.util.Locale.setDefault(language);
        }
    }

}
