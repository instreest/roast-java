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

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.Test;

import io.github.instreest.roast.utils.RouteUtils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * The index has to find the entries that {@link RouteEntry#matches(HttpMethod, String)} accepts, in the order in
 * which they were added.
 */
public class RouteIndexTest {

    private static final HttpMethod[] METHODS = {HttpMethod.get, HttpMethod.post, HttpMethod.before, HttpMethod.after};

    private static final String[] ROUTE_SEGMENTS =
        {"a", "b", "c", "a", "b", ":p", ":q", "*", "a*", ":p*", "caf\u00e9", "a b", "+", "*paths"};

    private static final String[] REQUEST_SEGMENTS =
        {"a", "b", "c", "a", "b", "x", "caf%C3%A9", "caf\u00e9", "a;v=1", "a%20b", "%61", "%zz", "%", "*", ":p", "a*"};

    @Test
    public void findsWhatEveryEntryMatches_forRandomRoutesAndPaths() {
        Random random = new Random(20261222);
        int matches = 0;
        for (int round = 0; round < 3000; round++) {
            List<RouteEntry> routes = new ArrayList<>();
            int count = random.nextInt(14);
            for (int i = 0; i < count; i++) {
                routes.add(entry(METHODS[random.nextInt(METHODS.length)],
                                 random.nextInt(8) == 0 ? RouteUtils.ALL_PATHS : path(random, ROUTE_SEGMENTS)));
            }
            RouteIndex index = new RouteIndex(routes);

            for (int i = 0; i < 40; i++) {
                HttpMethod method = METHODS[random.nextInt(METHODS.length)];
                // Also the paths of the routes themselves: the path of a route matches itself
                String path = random.nextInt(5) == 0 && !routes.isEmpty()
                    ? routes.get(random.nextInt(routes.size())).path
                    : path(random, REQUEST_SEGMENTS);

                List<RouteEntry> expected = new ArrayList<>();
                for (RouteEntry entry : routes) {
                    if (entry.matches(method, path)) {
                        expected.add(entry);
                    }
                }
                assertEquals(method + " " + path + " with the routes " + routes, expected, index.find(method, path));
                matches += expected.size();
            }
        }
        assertTrue("The random paths have to match routes, there were " + matches + " matches", matches > 10000);
    }

    @Test
    public void findsEntriesOfDifferentKindsInTheOrderTheyWereAdded() {
        List<RouteEntry> routes = List.of(
            entry(HttpMethod.get, "/users/*"),
            entry(HttpMethod.get, "/:kind/42"),
            entry(HttpMethod.post, "/users/42"),
            entry(HttpMethod.get, "/users/42"),
            entry(HttpMethod.get, "*"),
            entry(HttpMethod.get, "/users/:id"),
            entry(HttpMethod.get, "/users/42/"),
            entry(HttpMethod.get, "/users"));

        List<RouteEntry> found = new RouteIndex(routes).find(HttpMethod.get, "/users/42");

        assertEquals(List.of(routes.get(0), routes.get(1), routes.get(3), routes.get(4), routes.get(5)), found);
    }

    @Test
    public void wildcardAtTheEnd_matchesDeeperPathsAndTheEmptyRest() {
        RouteEntry files = entry(HttpMethod.get, "/files/*");
        RouteIndex index = new RouteIndex(List.of(files));

        assertEquals(List.of(files), index.find(HttpMethod.get, "/files/a"));
        assertEquals(List.of(files), index.find(HttpMethod.get, "/files/a/b/c"));
        assertEquals(List.of(files), index.find(HttpMethod.get, "/files/"));
        assertEquals(List.of(), index.find(HttpMethod.get, "/files"));
        assertEquals(List.of(), index.find(HttpMethod.get, "/other/a"));
    }

    @Test
    public void literalSegment_matchesTheEncodedSegmentOfARequest() {
        RouteEntry literal = entry(HttpMethod.before, "/caf\u00e9/menu");
        RouteIndex index = new RouteIndex(List.of(literal));

        assertEquals(List.of(literal), index.find(HttpMethod.before, "/caf%C3%A9/menu"));
        assertEquals(List.of(literal), index.find(HttpMethod.before, "/caf%C3%A9/menu;v=1"));
        assertEquals(List.of(), index.find(HttpMethod.before, "/caf%C3%A8/menu"));
    }

    @Test
    public void filterWithoutPath_matchesEveryPath() {
        RouteEntry filter = entry(HttpMethod.before, RouteUtils.ALL_PATHS);
        RouteEntry route = entry(HttpMethod.get, "/a");
        RouteIndex index = new RouteIndex(List.of(filter, route));

        assertEquals(List.of(filter), index.find(HttpMethod.before, "/"));
        assertEquals(List.of(filter), index.find(HttpMethod.before, "/a/b/"));
        assertEquals(List.of(), index.find(HttpMethod.after, "/a"));
        assertSame(route, index.find(HttpMethod.get, "/a").get(0));
    }

    private static RouteEntry entry(HttpMethod method, String path) {
        RouteEntry entry = new RouteEntry();
        entry.httpMethod = method;
        entry.path = path;
        entry.acceptedType = "*/*";
        entry.target = new Object();
        return entry;
    }

    private static String path(Random random, String[] segments) {
        StringBuilder path = new StringBuilder(random.nextInt(12) == 0 ? "" : "/");
        int count = random.nextInt(5);
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                path.append(random.nextInt(15) == 0 ? "//" : "/");
            }
            path.append(segments[random.nextInt(segments.length)]);
        }
        if (random.nextInt(3) == 0) {
            path.append('/');
        }
        return path.toString();
    }
}
