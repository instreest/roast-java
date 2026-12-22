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
package io.github.instreest.roast.embeddedserver;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.Test;

import io.github.instreest.roast.Service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Only the package of the embedded Jetty server may use Jetty, everything else uses the Jakarta APIs.
 */
public class ContainerIndependenceTest {

    private static final String JETTY_PACKAGE = "embeddedserver/jetty/";

    @Test
    public void onlyTheJettyPackageUsesJetty() throws Exception {
        assertEquals(List.of(), classesThatMention("org/eclipse/jetty/"));
    }

    @Test
    public void onlyTheListOfServersKnowsTheJettyPackage() throws Exception {
        assertEquals(List.of("embeddedserver/EmbeddedServers.class"),
                     classesThatMention("io/github/instreest/roast/" + JETTY_PACKAGE));
    }

    /**
     * @return the classes outside the Jetty package whose class file refers to classes with this prefix
     */
    private static List<String> classesThatMention(String prefix) throws Exception {
        URI location = Service.class.getResource("Service.class").toURI();
        Path root = Path.of(location).getParent();
        try (Stream<Path> files = Files.walk(root)) {
            List<Path> classes = files.filter(file -> file.toString().endsWith(".class")).toList();
            assertTrue("classes found: " + classes.size(), classes.size() > 50);
            return classes.stream()
                .filter(file -> read(file).contains(prefix))
                .map(file -> root.relativize(file).toString().replace('\\', '/'))
                .filter(name -> !name.startsWith(JETTY_PACKAGE))
                .sorted()
                .toList();
        }
    }

    private static String read(Path file) {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
