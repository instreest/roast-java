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

import java.net.InetAddress;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Recognises requests of a browser on this computer.
 */
final class LocalRequests {

    private static final List<String> PROXY_HEADERS = List.of("forwarded", "via", "x-real-ip");

    private LocalRequests() {
    }

    /**
     * @return true if the request comes from this computer and was made for an address of this computer
     */
    static boolean isLocal(HttpServletRequest request) {
        // A reverse proxy on this computer passes on the requests of others. The headers are also what the address
        // of the client is taken from if they are trusted, so a client could choose the address.
        for (String header : Collections.list(request.getHeaderNames())) {
            String name = header.toLowerCase(Locale.ROOT);
            if (PROXY_HEADERS.contains(name) || name.startsWith("x-forwarded-")) {
                return false;
            }
        }
        // The name is checked too: a foreign site can let its own name point to this computer (DNS rebinding)
        return isLoopbackAddress(request.getRemoteAddr()) && isLocalName(request.getServerName());
    }

    private static boolean isLocalName(String host) {
        if (host == null) {
            return false;
        }
        String name = host.toLowerCase(Locale.ROOT);
        return name.equals("localhost") || name.endsWith(".localhost") || isLoopbackAddress(host);
    }

    private static boolean isLoopbackAddress(String address) {
        if (address == null) {
            return false;
        }
        String literal = address.startsWith("[") && address.endsWith("]")
            ? address.substring(1, address.length() - 1)
            : address;
        try {
            // Does not look up names
            return InetAddress.ofLiteral(literal).isLoopbackAddress();
        } catch (IllegalArgumentException notAnAddress) {
            return false;
        }
    }
}
