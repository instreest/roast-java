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
package io.github.instreest.roast.route;

import java.util.List;

import org.junit.Test;

import io.github.instreest.roast.FilterImpl;
import io.github.instreest.roast.Request;
import io.github.instreest.roast.Response;
import io.github.instreest.roast.RouteImpl;
import io.github.instreest.roast.routematch.RouteMatch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Lookups after the routes have changed: the index of the routes has to follow the changes.
 */
public class RoutesTest {

    private static final String BROWSER = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";

    private final Routes routes = Routes.create();

    @Test
    public void routeThatIsAddedAfterALookup_isFound() {
        assertNull(routes.find(HttpMethod.get, "/late", null));

        RouteImpl late = route("/late");
        routes.add(HttpMethod.get, late);

        assertSame(late, routes.find(HttpMethod.get, "/late", null).getTarget());
    }

    @Test
    public void firstRouteThatWasAdded_isChosen() {
        RouteImpl parameter = route("/users/:id");
        RouteImpl literal = route("/users/me");
        routes.add(HttpMethod.get, parameter);
        routes.add(HttpMethod.get, literal);

        RouteMatch match = routes.find(HttpMethod.get, "/users/me", null);

        assertSame(parameter, match.getTarget());
        assertEquals("/users/:id", match.getMatchUri());
        assertEquals("/users/me", match.getRequestURI());
    }

    @Test
    public void removedRoute_isNoLongerFound() {
        routes.add(HttpMethod.get, route("/a"));
        routes.add(HttpMethod.post, route("/a"));
        assertNotNull(routes.find(HttpMethod.get, "/a", null));

        assertTrue(routes.remove("/a", "get"));

        assertNull(routes.find(HttpMethod.get, "/a", null));
        assertNotNull(routes.find(HttpMethod.post, "/a", null));
    }

    @Test
    public void clearedRoutes_areNoLongerFound() {
        routes.add(HttpMethod.get, route("/a"));
        assertNotNull(routes.find(HttpMethod.get, "/a", null));

        routes.clear();

        assertNull(routes.find(HttpMethod.get, "/a", null));
        assertTrue(routes.findAll().isEmpty());
    }

    @Test
    public void filters_areFoundInTheOrderTheyWereAdded() {
        FilterImpl all = filter(io.github.instreest.roast.utils.RouteUtils.ALL_PATHS);
        FilterImpl admin = filter("/admin/*");
        FilterImpl other = filter("/other");
        FilterImpl page = filter("/admin/page");
        routes.add(HttpMethod.before, admin);
        routes.add(HttpMethod.before, other);
        routes.add(HttpMethod.before, all);
        routes.add(HttpMethod.before, page);

        List<RouteMatch> matches = routes.findMultiple(HttpMethod.before, "/admin/page", BROWSER);

        assertEquals(3, matches.size());
        assertSame(admin, matches.get(0).getTarget());
        assertSame(all, matches.get(1).getTarget());
        assertSame(page, matches.get(2).getTarget());
    }

    @Test
    public void acceptType_selectsTheRoute() {
        RouteImpl json = route("/data", "application/json");
        RouteImpl any = route("/data");
        routes.add(HttpMethod.get, json);
        routes.add(HttpMethod.get, any);

        assertSame(json, routes.find(HttpMethod.get, "/data", "application/json").getTarget());
        assertSame(json, routes.find(HttpMethod.get, "/data", null).getTarget());
        assertSame(any, routes.find(HttpMethod.get, "/data", "text/plain").getTarget());
    }

    @Test
    public void acceptTypeThatRefusesEverything_findsNoRoute() {
        routes.add(HttpMethod.get, route("/data"));
        routes.add(HttpMethod.before, filter("/data"));

        // Twice: the answer for a header is kept
        for (int i = 0; i < 2; i++) {
            assertNotNull(routes.find(HttpMethod.get, "/data", BROWSER));
            assertNull(routes.find(HttpMethod.get, "/data", "*/*;q=0"));
            assertEquals(1, routes.findMultiple(HttpMethod.before, "/data", BROWSER).size());
            assertEquals(0, routes.findMultiple(HttpMethod.before, "/data", "*/*;q=0").size());
        }
    }

    private static RouteImpl route(String path) {
        return RouteImpl.create(path, (request, response) -> "");
    }

    private static RouteImpl route(String path, String acceptType) {
        return RouteImpl.create(path, acceptType, (request, response) -> "");
    }

    private static FilterImpl filter(String path) {
        return new FilterImpl(path, "*/*") {
            @Override
            public void handle(Request request, Response response) {
            }
        };
    }
}
