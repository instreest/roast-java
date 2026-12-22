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

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.http.Cookie;

/**
 * The attributes of a cookie, for {@link Response#cookie(String, String, CookieOptions)} and for the session cookie
 * ({@link Service#sessionCookie(CookieOptions)}). Only the attributes that are set are written:
 * <pre>{@code
 * response.cookie("theme", "dark", CookieOptions.create().path("/").maxAge(3600).sameSite(SameSite.LAX));
 * }</pre>
 * The attributes are passed to the cookie API of Jakarta Servlet ({@code Cookie.setAttribute}).
 */
public final class CookieOptions {

    private static final String SAME_SITE = "SameSite";

    private String path;
    private String domain;
    private Integer maxAge;
    private Boolean secure;
    private Boolean httpOnly;
    private final Map<String, String> attributes = new LinkedHashMap<>();

    private CookieOptions() {
    }

    /**
     * @return options without any attribute set
     */
    public static CookieOptions create() {
        return new CookieOptions();
    }

    /**
     * @param path the path the cookie is sent to, e.g. "/"
     * @return these options
     */
    public CookieOptions path(String path) {
        this.path = path;
        return this;
    }

    /**
     * @param domain the domain the cookie is sent to
     * @return these options
     */
    public CookieOptions domain(String domain) {
        this.domain = domain;
        return this;
    }

    /**
     * @param seconds the lifetime of the cookie in seconds; negative for a cookie that ends with the browser session
     * @return these options
     */
    public CookieOptions maxAge(int seconds) {
        this.maxAge = seconds;
        return this;
    }

    /**
     * @param secure true if the cookie is only sent over secure connections
     * @return these options
     */
    public CookieOptions secure(boolean secure) {
        this.secure = secure;
        return this;
    }

    /**
     * @param httpOnly true if scripts in the browser cannot read the cookie
     * @return these options
     */
    public CookieOptions httpOnly(boolean httpOnly) {
        this.httpOnly = httpOnly;
        return this;
    }

    /**
     * @param sameSite if the cookie is sent with requests from other sites. {@link SameSite#NONE} needs
     *                 {@code secure(true)}, browsers reject the cookie otherwise.
     * @return these options
     */
    public CookieOptions sameSite(SameSite sameSite) {
        return attribute(SAME_SITE, sameSite == null ? null : sameSite.value());
    }

    /**
     * Sets an attribute that has no method of its own, e.g. {@code attribute("Partitioned", "")}.
     *
     * @param name  the name of the attribute
     * @param value the value; an empty string for an attribute without a value, null to remove the attribute
     * @return these options
     */
    public CookieOptions attribute(String name, String value) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The name of a cookie attribute must not be empty");
        }
        if (value == null) {
            attributes.remove(name);
        } else {
            attributes.put(name, value);
        }
        return this;
    }

    /**
     * Sets the attributes on a cookie. Attributes that were not set in these options are left as they are.
     *
     * @param cookie the cookie
     */
    public void applyTo(Cookie cookie) {
        validate();
        if (path != null) {
            cookie.setPath(path);
        }
        if (domain != null) {
            cookie.setDomain(domain);
        }
        if (maxAge != null) {
            cookie.setMaxAge(maxAge);
        }
        if (secure != null) {
            cookie.setSecure(secure);
        }
        if (httpOnly != null) {
            cookie.setHttpOnly(httpOnly);
        }
        attributes.forEach(cookie::setAttribute);
    }

    /**
     * Sets the attributes on the configuration of the session cookie. Attributes that were not set in these options
     * are left as they are.
     *
     * @param sessionCookie the configuration of the session cookie
     */
    public void applyTo(SessionCookieConfig sessionCookie) {
        validate();
        if (path != null) {
            sessionCookie.setPath(path);
        }
        if (domain != null) {
            sessionCookie.setDomain(domain);
        }
        if (maxAge != null) {
            sessionCookie.setMaxAge(maxAge);
        }
        if (secure != null) {
            sessionCookie.setSecure(secure);
        }
        if (httpOnly != null) {
            sessionCookie.setHttpOnly(httpOnly);
        }
        attributes.forEach(sessionCookie::setAttribute);
    }

    /**
     * @throws IllegalArgumentException if the attributes contradict each other (SameSite=None without Secure)
     */
    void validate() {
        String sameSite = attributes.entrySet().stream()
            .filter(attribute -> attribute.getKey().equalsIgnoreCase(SAME_SITE))
            .map(Map.Entry::getValue)
            .findFirst()
            .orElse(null);
        if (SameSite.NONE.value().equalsIgnoreCase(sameSite) && !Boolean.TRUE.equals(secure)) {
            throw new IllegalArgumentException("A cookie with SameSite=None must be secure: browsers reject it "
                                                   + "otherwise. Add secure(true) to the cookie options.");
        }
    }
}
