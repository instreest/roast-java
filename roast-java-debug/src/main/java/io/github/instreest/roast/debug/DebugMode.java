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

import java.lang.management.ManagementFactory;
import java.util.List;

/**
 * Tells if the debug screen is enabled.
 */
final class DebugMode {

    static final String PROPERTY = "roast.debug";

    private static final List<String> JDWP_OPTIONS = List.of("-agentlib:jdwp=", "-Xrunjdwp:");

    private DebugMode() {
    }

    /**
     * Enabled by the system property {@value #PROPERTY}, or without it when an IDE has started this JVM to debug it.
     */
    static boolean isEnabled() {
        String property = System.getProperty(PROPERTY);
        if (property != null) {
            // "-Droast.debug" is the same as "-Droast.debug=true". A typing error does not enable it.
            return property.isEmpty() || Boolean.parseBoolean(property);
        }
        try {
            return isStartedByDebugger(ManagementFactory.getRuntimeMXBean().getInputArguments());
        } catch (LinkageError | RuntimeException e) {
            // A runtime image without the module java.management
            return false;
        }
    }

    /**
     * An IDE starts the JVM with the debug agent of the JDK and has it connect to the IDE. With "server=y" it is the
     * other way around: the JVM waits for a debugger, as for remote debugging, which is also done in production. Without
     * "server=y" the JVM does not even start if no debugger is waiting for it.
     *
     * @param jvmArguments the options the JVM was started with
     */
    static boolean isStartedByDebugger(List<String> jvmArguments) {
        boolean started = false;
        for (String argument : jvmArguments) {
            for (String option : JDWP_OPTIONS) {
                if (argument.startsWith(option)) {
                    if (List.of(argument.substring(option.length()).split(",")).contains("server=y")) {
                        return false;
                    }
                    started = true;
                }
            }
        }
        return started;
    }
}
