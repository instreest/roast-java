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
 * The values of the {@code SameSite} attribute of a cookie: it tells the browser if the cookie is sent with requests
 * that come from another site.
 */
public enum SameSite {

    /**
     * The cookie is only sent with requests that come from the site of the cookie.
     */
    STRICT("Strict"),

    /**
     * The cookie is also sent when the user navigates to the site from another site, e.g. by following a link.
     * Browsers treat a cookie without the attribute this way.
     */
    LAX("Lax"),

    /**
     * The cookie is sent with all requests. Browsers only accept it together with {@code Secure}.
     */
    NONE("None");

    private final String value;

    SameSite(String value) {
        this.value = value;
    }

    /**
     * @return the value as it is written to the {@code Set-Cookie} header
     */
    public String value() {
        return value;
    }
}
