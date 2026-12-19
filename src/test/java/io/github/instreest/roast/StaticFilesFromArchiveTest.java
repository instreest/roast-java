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
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import io.github.instreest.roast.util.HttpTestUtil;
import io.github.instreest.roast.util.HttpTestUtil.UrlResponse;

public class StaticFilesFromArchiveTest {

    private static HttpTestUtil testUtil;
    private static ClassLoader classLoader;
    private static ClassLoader initialClassLoader;

    @BeforeClass
    public static void setup() throws Exception {
        setupClassLoader();
        testUtil = new HttpTestUtil(4567);

        Class<?> roastClass = classLoader.loadClass("io.github.instreest.roast.Roast");

        Method staticFileLocationMethod = roastClass.getMethod("staticFileLocation", String.class);
        staticFileLocationMethod.invoke(null, "/public-jar");

        Method initMethod = roastClass.getMethod("init");
        initMethod.invoke(null);

        Method awaitInitializationMethod = roastClass.getMethod("awaitInitialization");
        awaitInitializationMethod.invoke(null);
    }

    @AfterClass
    public static void resetClassLoader() {
        Thread.currentThread().setContextClassLoader(initialClassLoader);
    }

    private static void setupClassLoader() throws Exception {
        ClassLoader extendedClassLoader = createExtendedClassLoader();
        initialClassLoader = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(extendedClassLoader);
        classLoader = extendedClassLoader;
    }

    private static URLClassLoader createExtendedClassLoader() throws Exception {
        // The system class loader is no longer an URLClassLoader (Java 9+), so the class path is read instead.
        String[] classPath = System.getProperty("java.class.path").split(File.pathSeparator);
        URL[] urls = new URL[classPath.length + 1];
        for (int i = 0; i < classPath.length; i++) {
            urls[i] = new File(classPath[i]).toURI().toURL();
        }

        URL publicJar = StaticFilesFromArchiveTest.class.getResource("/public-jar.zip");
        urls[urls.length - 1] = publicJar;

        // no application classLoader as parent because Roast and the static resources need to be loaded from the
        // same classloader
        return new URLClassLoader(urls, ClassLoader.getPlatformClassLoader());
    }

    @Test
    public void testCss() throws Exception {
        UrlResponse response = testUtil.doMethod("GET", "/css/style.css", null);

        String expectedContentType = response.headers.get("Content-Type");
        assertEquals(expectedContentType, "text/css");

        String body = response.body;
        assertEquals("Content of css file", body);
    }
}
