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
package io.github.instreest.roast.debug;

import java.util.List;

import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DebugModeTest {

    @After
    public void tearDown() {
        System.clearProperty(DebugMode.PROPERTY);
    }

    @Test
    public void startedByIde() {
        assertStarted(true, "-agentlib:jdwp=transport=dt_socket,suspend=y,address=localhost:51234"); // Eclipse
        assertStarted(true, "-agentlib:jdwp=transport=dt_socket,address=127.0.0.1:51234,suspend=y,server=n"); // IntelliJ IDEA
        assertStarted(true, "-Xrunjdwp:transport=dt_socket,address=localhost:51234,suspend=y"); // VS Code
    }

    @Test
    public void waitingForDebugger_isNotStartedByIde() {
        assertStarted(false, "-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005");
        assertStarted(false, "-agentlib:jdwp=transport=dt_socket,address=5005,suspend=y,server=y");
        assertStarted(false, "-Xrunjdwp:transport=dt_socket,server=y,suspend=n,address=5005");
    }

    @Test
    public void withoutDebugger_isNotStartedByIde() {
        assertStarted(false);
        assertStarted(false, "-Xdebug", "-Xmx1g", "-Dargument=-agentlib:jdwp=suspend=y", "-agentlib:other=suspend=y");
    }

    @Test
    public void property_decidesWhenItIsSet() {
        for (String on : List.of("true", "TRUE", "")) {
            System.setProperty(DebugMode.PROPERTY, on);
            assertTrue(on, DebugMode.isEnabled());
        }
        for (String off : List.of("false", "ture", "1")) {
            System.setProperty(DebugMode.PROPERTY, off);
            assertFalse(off, DebugMode.isEnabled());
        }
    }

    private static void assertStarted(boolean expected, String... jvmArguments) {
        List<String> arguments = List.of(jvmArguments);
        if (expected) {
            assertTrue(arguments.toString(), DebugMode.isStartedByDebugger(arguments));
        } else {
            assertFalse(arguments.toString(), DebugMode.isStartedByDebugger(arguments));
        }
    }
}
