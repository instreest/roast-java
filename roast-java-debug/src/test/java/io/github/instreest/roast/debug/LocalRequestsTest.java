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

import java.util.Collections;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class LocalRequestsTest {

    @Test
    public void requestsOfThisComputer() {
        assertTrue(isLocal("127.0.0.1", "localhost"));
        assertTrue(isLocal("127.0.0.1", "127.0.0.1"));
        assertTrue(isLocal("0:0:0:0:0:0:0:1", "[::1]"));
        assertTrue(isLocal("[::1]", "app.LOCALHOST"));
    }

    @Test
    public void requestsOfOthers() {
        assertFalse(isLocal("192.168.0.10", "localhost"));
        assertFalse(isLocal(null, "localhost"));
        assertFalse(isLocal("client.example", "localhost"));
    }

    @Test
    public void foreignNameForThisComputer() {
        assertFalse(isLocal("127.0.0.1", "attacker.example"));
        assertFalse(isLocal("127.0.0.1", "localhost.attacker.example"));
        assertFalse(isLocal("127.0.0.1", "127.0.0.1.attacker.example"));
        assertFalse(isLocal("127.0.0.1", null));
    }

    @Test
    public void requestsPassedOnByAProxy() {
        assertFalse(isLocal("127.0.0.1", "localhost", "X-Forwarded-For"));
        assertFalse(isLocal("127.0.0.1", "localhost", "Host", "forwarded"));
        assertTrue(isLocal("127.0.0.1", "localhost", "Host", "Accept"));
    }

    private static boolean isLocal(String address, String host, String... headers) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn(address);
        when(request.getServerName()).thenReturn(host);
        when(request.getHeaderNames()).thenReturn(Collections.enumeration(List.of(headers)));
        return LocalRequests.isLocal(request);
    }
}
