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

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.Test;

import io.github.instreest.roast.util.SparkTestUtil;

/**
 * Runs the application written as a compact source file (JEP 512), the way the Java launcher does.
 */
public class CompactSourceFileTest {

    @AfterClass
    public static void tearDown() {
        Spark.stop();
        Spark.awaitStop();
    }

    @Test
    public void applicationInCompactSourceFile_servesRequests() throws Exception {
        // The implicitly declared class is named after its source file and lives in the unnamed package
        Class<?> application = Class.forName("HelloWorldCompact");
        Constructor<?> constructor = application.getDeclaredConstructor();
        constructor.setAccessible(true);
        Method main = application.getDeclaredMethod("main");
        main.setAccessible(true);

        main.invoke(constructor.newInstance());
        Spark.awaitInitialization();

        SparkTestUtil.UrlResponse response = new SparkTestUtil(4567).doMethod("GET", "/hello", null);
        Assert.assertEquals(200, response.status);
        Assert.assertEquals("Hello World!", response.body);
    }
}
