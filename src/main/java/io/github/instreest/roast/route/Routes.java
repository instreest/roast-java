/*
 * Copyright 2011- Per Wendel
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *  
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast"; the routes
 * of a request are looked up in an index (RouteIndex.java) instead of testing every route, the result of the
 * content negotiation for routes without an accept type is kept, and changes of the routes are synchronized.
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.route;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.instreest.roast.FilterImpl;
import io.github.instreest.roast.RouteImpl;
import io.github.instreest.roast.routematch.RouteMatch;
import io.github.instreest.roast.utils.MimeParse;
import io.github.instreest.roast.utils.StringUtils;

/**
 * Holds the routes and performs matching from HTTP requests to routes.
 * Works as Sinatra's, ie. if there are more than one match the one that was mapped first is chosen.
 *
 * @author Per Wendel
 */
public class Routes {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(Routes.class);

    /** The accept type of a route or filter that was added without one. */
    private static final String ANY_TYPE = "*/*";

    private static final int KNOWN_ACCEPT_HEADERS_LIMIT = 256;
    private static final int KNOWN_ACCEPT_HEADER_MAX_LENGTH = 512;

    /**
     * Tells for the Accept header of a request if it accepts a route of {@link #ANY_TYPE}. Clients send few
     * different headers, and the answer only depends on the header. The headers come from clients: neither long
     * nor many of them are kept.
     */
    private static final Map<String, Boolean> KNOWN_ACCEPT_HEADERS = new ConcurrentHashMap<>();

    /** Guarded by itself. Requests do not read it, they read the index. */
    private final List<RouteEntry> routes;

    /** Describes {@link #routes}, or is null after they have changed: the next lookup builds it again. */
    private volatile RouteIndex index;

    public static Routes create() {
        return new Routes();
    }

    /**
     * Constructor
     */
    protected Routes() {
        routes = new ArrayList<>();
    }

    /**
     * Add a route
     *
     * @param httpMethod the http-method of the route
     * @param route      the route to add
     */
    public void add(HttpMethod httpMethod, RouteImpl route) {
        add(httpMethod, route.getPath() , route.getAcceptType(), route);
    }

    /**
     * Add a filter
     *
     * @param httpMethod the http-method of the route
     * @param filter     the filter to add
     */
    public void add(HttpMethod httpMethod, FilterImpl filter) {
        add(httpMethod, filter.getPath() , filter.getAcceptType(), filter);
    }

    /**
     * finds target for a requested route
     *
     * @param httpMethod the http method
     * @param path       the path
     * @param acceptType the accept type
     * @return the target
     */
    public RouteMatch find(HttpMethod httpMethod, String path, String acceptType) {
        List<RouteEntry> routeEntries = this.findTargetsForRequestedRoute(httpMethod, path);
        RouteEntry entry = findTargetWithGivenAcceptType(routeEntries, acceptType);
        return entry != null ? new RouteMatch(entry.target, entry.path, path, acceptType, httpMethod) : null;
    }

    /**
     * Finds multiple targets for a requested route.
     *
     * @param httpMethod the http method
     * @param path       the route path
     * @param acceptType the accept type
     * @return the targets
     */
    public List<RouteMatch> findMultiple(HttpMethod httpMethod, String path, String acceptType) {
        List<RouteMatch> matchSet = new ArrayList<>();
        List<RouteEntry> routeEntries = findTargetsForRequestedRoute(httpMethod, path);

        for (RouteEntry routeEntry : routeEntries) {
            if (acceptType != null) {
                if (accepts(acceptType, routeEntry.acceptedType)) {
                    matchSet.add(new RouteMatch(routeEntry.target, routeEntry.path, path, acceptType, httpMethod));
                }
            } else {
                matchSet.add(new RouteMatch(routeEntry.target, routeEntry.path, path, acceptType, httpMethod));
            }
        }

        return matchSet;
    }

    /**
     * @return the targets
     */
    public List<RouteMatch> findAll() {
        List<RouteMatch> matchSet = new ArrayList<>();
        List<RouteEntry> routeEntries;
        synchronized (routes) {
            routeEntries = new ArrayList<>(routes);
        }

        for (RouteEntry routeEntry : routeEntries) {
            matchSet.add(new RouteMatch(routeEntry.target, routeEntry.path, "ALL_ROUTES", routeEntry.acceptedType, routeEntry.httpMethod));
        }

        return matchSet;
    }

    /**
     * ¨Clear all routes
     */
    public void clear() {
        synchronized (routes) {
            routes.clear();
            index = null;
        }
    }

    /**
     * Removes a particular route from the collection of those that have been previously routed.
     * Search for a previously established routes using the given path and HTTP method, removing
     * any matches that are found.
     *
     * @param path       the route path
     * @param httpMethod the http method
     * @return <tt>true</tt> if this a matching route has been previously routed
     * @throws IllegalArgumentException if <tt>path</tt> is null or blank or if <tt>httpMethod</tt> is null, blank
     *                                  or an invalid HTTP method
     * @since 2.2
     */
    public boolean remove(String path, String httpMethod) {
        if (StringUtils.isEmpty(path)) {
            throw new IllegalArgumentException("path cannot be null or blank");
        }

        if (StringUtils.isEmpty(httpMethod)) {
            throw new IllegalArgumentException("httpMethod cannot be null or blank");
        }

        // Catches invalid input and throws IllegalArgumentException
        HttpMethod method = HttpMethod.valueOf(httpMethod);

        return removeRoute(method, path);
    }

    /**
     * Removes a particular route from the collection of those that have been previously routed.
     * Search for a previously established routes using the given path and removes any matches that are found.
     *
     * @param path the route path
     * @return <tt>true</tt> if this a matching route has been previously routed
     * @throws java.lang.IllegalArgumentException if <tt>path</tt> is null or blank
     * @since 2.2
     */
    public boolean remove(String path) {
        if (StringUtils.isEmpty(path)) {
            throw new IllegalArgumentException("path cannot be null or blank");
        }

        return removeRoute((HttpMethod) null, path);
    }

    //////////////////////////////////////////////////
    // PRIVATE METHODS
    //////////////////////////////////////////////////

    private void add(HttpMethod method, String url, String acceptedType, Object target) {
        RouteEntry entry = new RouteEntry();
        entry.httpMethod = method;
        entry.path = url;
        entry.target = target;
        entry.acceptedType = acceptedType;
        LOG.debug("Adds route: " + entry);
        // Adds to end of list
        synchronized (routes) {
            routes.add(entry);
            index = null;
        }
    }

    //can be cached? I don't think so.
    private Map<String, RouteEntry> getAcceptedMimeTypes(List<RouteEntry> routes) {
        Map<String, RouteEntry> acceptedTypes = new HashMap<>();

        for (RouteEntry routeEntry : routes) {
            if (!acceptedTypes.containsKey(routeEntry.acceptedType)) {
                acceptedTypes.put(routeEntry.acceptedType, routeEntry);
            }
        }

        return acceptedTypes;
    }

    private boolean routeWithGivenAcceptType(String bestMatch) {
        return !MimeParse.NO_MIME_TYPE.equals(bestMatch);
    }

    /**
     * @param acceptType   the Accept header of a request
     * @param acceptedType the accept type of a route or filter
     * @return true if the request accepts the type
     */
    private boolean accepts(String acceptType, String acceptedType) {
        if (!ANY_TYPE.equals(acceptedType)) {
            return routeWithGivenAcceptType(MimeParse.bestMatch(Arrays.asList(acceptedType), acceptType));
        }
        Boolean known = KNOWN_ACCEPT_HEADERS.get(acceptType);
        if (known != null) {
            return known;
        }
        boolean accepts = routeWithGivenAcceptType(MimeParse.bestMatch(Arrays.asList(ANY_TYPE), acceptType));
        if (acceptType.length() <= KNOWN_ACCEPT_HEADER_MAX_LENGTH
            && KNOWN_ACCEPT_HEADERS.size() < KNOWN_ACCEPT_HEADERS_LIMIT) {
            KNOWN_ACCEPT_HEADERS.put(acceptType, accepts);
        }
        return accepts;
    }

    private static boolean allOfAnyType(List<RouteEntry> routeEntries) {
        for (RouteEntry routeEntry : routeEntries) {
            if (!ANY_TYPE.equals(routeEntry.acceptedType)) {
                return false;
            }
        }
        return true;
    }

    private List<RouteEntry> findTargetsForRequestedRoute(HttpMethod httpMethod, String path) {
        return index().find(httpMethod, path);
    }

    private RouteIndex index() {
        RouteIndex current = index;
        if (current == null) {
            synchronized (routes) {
                current = index;
                if (current == null) {
                    current = new RouteIndex(routes);
                    index = current;
                }
            }
        }
        return current;
    }

    // TODO: I believe this feature has impacted performance. Optimization?
    private RouteEntry findTargetWithGivenAcceptType(List<RouteEntry> routeMatches, String acceptType) {
        if (acceptType != null && routeMatches.size() > 0) {
            if (allOfAnyType(routeMatches)) {
                // No route has an accept type: the first one is chosen, if the request accepts anything at all
                return accepts(acceptType, ANY_TYPE) ? routeMatches.get(0) : null;
            }
            Map<String, RouteEntry> acceptedMimeTypes = getAcceptedMimeTypes(routeMatches);
            String bestMatch = MimeParse.bestMatch(acceptedMimeTypes.keySet(), acceptType);

            if (routeWithGivenAcceptType(bestMatch)) {
                return acceptedMimeTypes.get(bestMatch);
            } else {
                return null;
            }
        } else {
            if (routeMatches.size() > 0) {
                return routeMatches.get(0);
            }
        }

        return null;
    }

    private boolean removeRoute(HttpMethod httpMethod, String path) {
        synchronized (routes) {
            return removeRouteLocked(httpMethod, path);
        }
    }

    private boolean removeRouteLocked(HttpMethod httpMethod, String path) {
        List<RouteEntry> forRemoval = new ArrayList<>();

        for (RouteEntry routeEntry : routes) {
            HttpMethod httpMethodToMatch = httpMethod;

            if (httpMethod == null) {
                // Use the routeEntry's HTTP method if none was given, so that only path is used to match.
                httpMethodToMatch = routeEntry.httpMethod;
            }

            if (routeEntry.matches(httpMethodToMatch, path)) {
                LOG.debug("Removing path {}", path, httpMethod == null ? "" : " with HTTP method " + httpMethod);

                forRemoval.add(routeEntry);
            }
        }

        index = null;
        return routes.removeAll(forRemoval);
    }
}
