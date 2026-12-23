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
package io.github.instreest.roast.servlet;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.Test;

import jakarta.servlet.http.HttpServletRequest;

public class FilterToolsTest {

    private static HttpServletRequest request(String contextPath, String requestUri) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getContextPath()).thenReturn(contextPath);
        when(request.getRequestURI()).thenReturn(requestUri);
        return request;
    }

    @Test
    public void relativePath_ofAFilterOnAllPaths() {
        assertEquals("/hello", FilterTools.getRelativePath(request("", "/hello"), ""));
        assertEquals("/hello", FilterTools.getRelativePath(request("/context", "/context/hello"), ""));
        assertEquals("/", FilterTools.getRelativePath(request("/context", "/context"), ""));
    }

    @Test
    public void relativePath_ofAFilterOnAPath() {
        assertEquals("/hello", FilterTools.getRelativePath(request("/context", "/context/app/hello"), "app/"));
        assertEquals("/", FilterTools.getRelativePath(request("/context", "/context/app"), "app/"));
    }

    @Test
    public void relativePath_isNotDecoded() {
        assertEquals("/caf%C3%A9;v=1/a%2Fb",
                     FilterTools.getRelativePath(request("/context", "/context/app/caf%C3%A9;v=1/a%2Fb"), "app/"));
    }

    @Test
    public void relativePath_hasNoDotSegments() {
        assertEquals("/admin", FilterTools.getRelativePath(request("/context", "/context/app/x/../admin"), "app/"));
        assertEquals("/admin", FilterTools.getRelativePath(request("/context", "/context/./app/./admin"), "app/"));
        assertEquals("/admin", FilterTools.getRelativePath(request("/context", "/x/../context/admin"), ""));
    }
}
