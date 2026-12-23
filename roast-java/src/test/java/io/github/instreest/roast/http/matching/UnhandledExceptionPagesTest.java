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
package io.github.instreest.roast.http.matching;

import java.util.List;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class UnhandledExceptionPagesTest {

    @Test
    public void render_withoutImplementation_shouldReturnNull() {
        assertNull(UnhandledExceptionPages.load().render(new Exception(), null));
    }

    @Test
    public void render_shouldUseTheFirstPage() {
        UnhandledExceptionPages pages = new UnhandledExceptionPages(List.of(
            (exception, request) -> null,
            (exception, request) -> "first " + exception.getMessage(),
            (exception, request) -> "second"));

        assertEquals("first x", pages.render(new Exception("x"), null));
    }

    @Test
    public void render_whenAnImplementationFails_shouldUseTheNextOne() {
        UnhandledExceptionPages pages = new UnhandledExceptionPages(List.of(
            (exception, request) -> {
                throw new IllegalStateException("failure of the page");
            },
            (exception, request) -> {
                throw new NoClassDefFoundError("missing");
            },
            (exception, request) -> "next"));

        assertEquals("next", pages.render(new Exception(), null));
    }
}
