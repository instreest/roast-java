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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import jakarta.servlet.http.Cookie;

public class CookieOptionsTest {

    @Test
    public void appliesTheAttributesThatAreSet() {
        Cookie cookie = new Cookie("name", "value");

        CookieOptions.create().path("/app").domain("example.org").maxAge(60).secure(true).httpOnly(true)
            .sameSite(SameSite.STRICT).attribute("Partitioned", "").applyTo(cookie);

        assertEquals("/app", cookie.getPath());
        assertEquals("example.org", cookie.getDomain());
        assertEquals(60, cookie.getMaxAge());
        assertTrue(cookie.getSecure());
        assertTrue(cookie.isHttpOnly());
        assertEquals("Strict", cookie.getAttribute("SameSite"));
        assertEquals("", cookie.getAttribute("Partitioned"));
    }

    @Test
    public void leavesAttributesThatAreNotSetAlone() {
        Cookie cookie = new Cookie("name", "value");
        cookie.setPath("/kept");
        cookie.setHttpOnly(true);

        CookieOptions.create().applyTo(cookie);

        assertEquals("/kept", cookie.getPath());
        assertTrue(cookie.isHttpOnly());
        assertFalse(cookie.getSecure());
        assertEquals(-1, cookie.getMaxAge());
        assertNull(cookie.getAttribute("SameSite"));
    }

    @Test
    public void sameSiteNoneNeedsSecure() {
        Cookie cookie = new Cookie("name", "value");

        assertThrows(IllegalArgumentException.class,
                     () -> CookieOptions.create().sameSite(SameSite.NONE).applyTo(cookie));
        assertThrows(IllegalArgumentException.class,
                     () -> CookieOptions.create().attribute("samesite", "none").secure(false).applyTo(cookie));

        CookieOptions.create().sameSite(SameSite.NONE).secure(true).applyTo(cookie);
        assertEquals("None", cookie.getAttribute("SameSite"));
    }

    @Test
    public void anAttributeCanBeRemovedAgain() {
        Cookie cookie = new Cookie("name", "value");

        CookieOptions.create().sameSite(SameSite.LAX).sameSite(null).applyTo(cookie);

        assertNull(cookie.getAttribute("SameSite"));
    }

    @Test
    public void anAttributeNeedsAName() {
        assertThrows(IllegalArgumentException.class, () -> CookieOptions.create().attribute(" ", "x"));
    }

    @Test
    public void sessionCookieOptions_areCheckedWhenTheyAreSet() {
        Service service = Service.ignite();

        assertThrows(IllegalArgumentException.class,
                     () -> service.sessionCookie(CookieOptions.create().sameSite(SameSite.NONE)));
    }
}
