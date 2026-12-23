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
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.instreest.roast.utils.RouteUtils;
import io.github.instreest.roast.utils.urldecoding.UrlDecode;

/**
 * An immutable index of the routes and filters: a tree of path segments for each HTTP method.
 * <p>
 * {@link #find(HttpMethod, String)} returns the entries that {@link RouteEntry#matches(HttpMethod, String)} accepts,
 * in the order in which they were added, but without testing every entry: it splits the request path once and
 * follows the tree. The cost of a lookup depends on the number of segments of the request path, no longer on the
 * number of routes.
 * <p>
 * An index describes the routes it was built from. {@link Routes} builds a new one after routes have changed.
 */
final class RouteIndex {

    private static final Comparator<Indexed> BY_ORDER = Comparator.comparingInt(indexed -> indexed.order);

    /** A HashMap, because a route can be added without an HTTP method (null). */
    private final Map<HttpMethod, MethodIndex> methods = new HashMap<>();

    RouteIndex(List<RouteEntry> routes) {
        int order = 0;
        for (RouteEntry entry : routes) {
            methods.computeIfAbsent(entry.httpMethod, method -> new MethodIndex()).add(new Indexed(order++, entry));
        }
    }

    /**
     * @param httpMethod the HTTP method of the request, or the kind of filter
     * @param path       the path of the request
     * @return the entries that match, in the order in which they were added. The list is not shared.
     */
    List<RouteEntry> find(HttpMethod httpMethod, String path) {
        MethodIndex index = methods.get(httpMethod);
        if (index == null) {
            return new ArrayList<>(0);
        }
        List<Indexed> found = new ArrayList<>(index.allPaths);
        collect(index.root, segments(path), 0, path.endsWith("/"), found);

        // The entries of one node are in order, entries of different nodes are not
        boolean ordered = true;
        for (int i = 1; i < found.size() && ordered; i++) {
            ordered = found.get(i - 1).order < found.get(i).order;
        }
        if (!ordered) {
            found.sort(BY_ORDER);
        }
        List<RouteEntry> entries = new ArrayList<>(found.size());
        for (Indexed indexed : found) {
            entries.add(indexed.entry);
        }
        return entries;
    }

    private static void collect(Node node, String[] segments, int depth, boolean endsWithSlash, List<Indexed> found) {
        if (depth == segments.length) {
            for (Indexed indexed : node.complete) {
                // Either both paths end with a slash or none of them, unless the route ends with a wildcard
                if (indexed.endsWithWildcard || indexed.endsWithSlash == endsWithSlash) {
                    found.add(indexed);
                }
            }
            if (endsWithSlash) {
                found.addAll(node.beforeEmptyRest);
            }
            return;
        }
        found.addAll(node.beforeRest);

        String segment = segments[depth];
        if (node.literals != null) {
            Node child = node.literals.get(segment);
            if (child != null) {
                collect(child, segments, depth + 1, endsWithSlash, found);
            }
            // A literal segment of a route is also the segment of a request that is it after decoding
            String decoded = decoded(segment);
            if (decoded != null) {
                child = node.literals.get(decoded);
                if (child != null) {
                    collect(child, segments, depth + 1, endsWithSlash, found);
                }
            }
        }
        if (node.any != null) {
            collect(node.any, segments, depth + 1, endsWithSlash, found);
        }
    }

    /**
     * @return the decoded segment without its path parameters, or null if that is the segment itself or the
     * segment cannot be decoded
     */
    private static String decoded(String segment) {
        if (segment.indexOf('%') < 0 && segment.indexOf(';') < 0) {
            return null;
        }
        try {
            String decoded = UrlDecode.path(segment);
            return decoded.equals(segment) ? null : decoded;
        } catch (IllegalArgumentException | IndexOutOfBoundsException notDecodable) {
            return null;
        }
    }

    /**
     * Splits a path at its slashes. Empty segments are left out, as in {@link RouteUtils#convertRouteToList}.
     */
    private static String[] segments(String path) {
        int length = path.length();
        int count = 0;
        for (int i = 0; i < length; i++) {
            if (path.charAt(i) != '/' && (i == 0 || path.charAt(i - 1) == '/')) {
                count++;
            }
        }
        String[] segments = new String[count];
        int index = 0;
        int start = 0;
        for (int i = 0; i <= length; i++) {
            if (i == length || path.charAt(i) == '/') {
                if (i > start) {
                    segments[index++] = path.substring(start, i);
                }
                start = i + 1;
            }
        }
        return segments;
    }

    private static boolean matchesAnySegment(String routeSegment) {
        return RouteUtils.isParam(routeSegment) || RouteUtils.isSplat(routeSegment);
    }

    private static boolean isFilter(HttpMethod httpMethod) {
        return httpMethod == HttpMethod.before || httpMethod == HttpMethod.after
            || httpMethod == HttpMethod.afterafter;
    }

    /** An entry and where it is in the order of all entries. */
    private static final class Indexed {

        final int order;
        final RouteEntry entry;
        final boolean endsWithWildcard;
        final boolean endsWithSlash;

        Indexed(int order, RouteEntry entry) {
            this.order = order;
            this.entry = entry;
            this.endsWithWildcard = entry.path.endsWith("*");
            this.endsWithSlash = entry.path.endsWith("/");
        }
    }

    /** The entries of one HTTP method. */
    private static final class MethodIndex {

        /** Filters that were added without a path: they match every request. */
        final List<Indexed> allPaths = new ArrayList<>(0);
        final Node root = new Node();

        void add(Indexed indexed) {
            RouteEntry entry = indexed.entry;
            if (isFilter(entry.httpMethod) && entry.path.equals(RouteUtils.ALL_PATHS)) {
                allPaths.add(indexed);
                return;
            }
            Node parent = null;
            Node node = root;
            String last = null;
            for (String segment : segments(entry.path)) {
                parent = node;
                node = node.child(segment);
                last = segment;
            }
            node.complete = with(node.complete, indexed);
            if (indexed.endsWithWildcard) {
                // "/files/*" is also the route of "/files/a/b"
                node.beforeRest = with(node.beforeRest, indexed);
                if (parent != null && matchesAnySegment(last)) {
                    // ... and of "/files/", where nothing follows the slash
                    parent.beforeEmptyRest = with(parent.beforeEmptyRest, indexed);
                }
            }
        }

        private static List<Indexed> with(List<Indexed> list, Indexed indexed) {
            List<Indexed> extended = list.isEmpty() ? new ArrayList<>(1) : list;
            extended.add(indexed);
            return extended;
        }
    }

    /** The routes whose path leads to here: the segments of the path are the way from the root to this node. */
    private static final class Node {

        /** The next segment is this text. */
        Map<String, Node> literals;
        /** The next segment is a parameter (":name") or a wildcard ("*"): any segment of a request. */
        Node any;

        /** Entries for a request path that ends here. */
        List<Indexed> complete = List.of();
        /** Entries for a request path with more segments: their path ends with a wildcard. */
        List<Indexed> beforeRest = List.of();
        /**
         * Entries with one more segment, for a request path that ends here with a slash: that segment matches
         * any segment and their path ends with a wildcard.
         */
        List<Indexed> beforeEmptyRest = List.of();

        Node child(String routeSegment) {
            if (matchesAnySegment(routeSegment)) {
                if (any == null) {
                    any = new Node();
                }
                return any;
            }
            if (literals == null) {
                literals = new HashMap<>();
            }
            return literals.computeIfAbsent(routeSegment, segment -> new Node());
        }
    }
}
