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

import java.io.BufferedReader;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.sun.jdi.Bootstrap;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.Connector;
import com.sun.jdi.connect.ListeningConnector;

import org.junit.Test;

import io.github.instreest.roast.Service;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Starts an application in its own JVM, the way an IDE and other tools do it.
 */
public class DebugLaunchTest {

    /** The application: nothing in it refers to the debug screen. */
    public static final class Application {
        public static void main(String[] args) {
            Service service = Service.ignite().port(0);
            service.get("/", (request, response) -> {
                throw new IllegalStateException("shown while debugging");
            });
            service.awaitInitialization();
            System.out.println("PORT=" + service.port());
        }
    }

    @Test(timeout = 60_000)
    public void startedByIde_shouldShowTheScreen() throws Exception {
        assertTrue(pageWhenDebugged().contains("shown while debugging"));
    }

    @Test(timeout = 60_000)
    public void startedByIde_withPropertyFalse_shouldNotShowTheScreen() throws Exception {
        assertFalse(pageWhenDebugged("-Droast.debug=false").contains("shown while debugging"));
    }

    @Test(timeout = 60_000)
    public void startedWithoutDebugger_shouldNotShowTheScreen() throws Exception {
        assertFalse(page(start()).contains("shown while debugging"));
    }

    @Test(timeout = 60_000)
    public void startedForRemoteDebugging_shouldNotShowTheScreen() throws Exception {
        Process process = start("-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,quiet=y,address=127.0.0.1:0");
        assertFalse(page(process).contains("shown while debugging"));
    }

    /** Listens for the JVM and starts it, as an IDE does. */
    private static String pageWhenDebugged(String... jvmArguments) throws Exception {
        ListeningConnector connector = Bootstrap.virtualMachineManager().listeningConnectors().stream()
            .filter(c -> c.transport().name().equals("dt_socket")).findFirst().orElseThrow();
        Map<String, Connector.Argument> arguments = connector.defaultArguments();
        arguments.get("localAddress").setValue("127.0.0.1");
        String address = connector.startListening(arguments);
        try {
            List<String> options = new ArrayList<>(List.of(jvmArguments));
            options.add("-agentlib:jdwp=transport=dt_socket,suspend=y,address=127.0.0.1:"
                            + address.substring(address.lastIndexOf(':') + 1));
            Process process = start(options.toArray(String[]::new));
            try {
                VirtualMachine machine = connector.accept(arguments);
                machine.resume();
                return page(process);
            } finally {
                process.destroyForcibly();
            }
        } finally {
            connector.stopListening(arguments);
        }
    }

    private static Process start(String... jvmArguments) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(List.of(jvmArguments));
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), Application.class.getName()));
        return new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
    }

    private static String page(Process process) throws Exception {
        try (BufferedReader output = process.inputReader(StandardCharsets.UTF_8);
             HttpClient client = HttpClient.newHttpClient()) {
            String line = output.readLine();
            while (line != null && !line.startsWith("PORT=")) {
                line = output.readLine();
            }
            assertTrue("the application did not start", line != null);
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + line.substring(5) + "/"))
                .header("Accept", "text/html").build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertTrue(response.statusCode() == 500);
            return response.body();
        } finally {
            process.destroyForcibly();
            process.waitFor(10, TimeUnit.SECONDS);
        }
    }
}
