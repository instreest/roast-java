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
package io.github.instreest.roast;

/**
 * Renders the page for an exception that a route or filter has thrown and that the application does not handle
 * ({@link Service#exception}). Meant for tools that support development, such as the module roast-java-debug.
 * <p>
 * Implementations are found with the {@link java.util.ServiceLoader}, so they are used when they are on the class path
 * and nothing has to be changed in the application. They are created when the server starts, and used by all requests
 * at the same time.
 */
public interface UnhandledExceptionPage {

    /**
     * Renders the page. The response has the status 500; the page is sent as HTML in UTF-8, and takes precedence over
     * the page set with {@link Service#internalServerError}.
     *
     * @param exception the exception
     * @param request   the request that failed
     * @return the page, null to answer the request as if this implementation did not exist
     */
    String render(Exception exception, Request request);
}
