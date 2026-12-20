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
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast",
 * and rename of the class from "SparkUtils" to "RouteUtils".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.utils;

import java.util.ArrayList;
import java.util.List;

import io.github.instreest.roast.utils.urldecoding.UrlDecode;

/**
 * Some utility methods
 *
 * @author Per Wendel
 */
public final class RouteUtils {

    public static final String ALL_PATHS = "+/*paths";

    private RouteUtils() {
    }

    public static List<String> convertRouteToList(String route) {
        String[] pathArray = route.split("/");
        List<String> path = new ArrayList<>();
        for (String p : pathArray) {
            if (p.length() > 0) {
                path.add(p);
            }
        }
        return path;
    }

    /**
     * Removes the "." and ".." segments of a request path (RFC 3986, 5.2.4), so that the path is the one that the
     * container resolved for {@code getPathInfo()}. Routes and filters are matched against the result: otherwise
     * "/x/../admin" would pass a filter on "/admin" and still be answered by a route with a wildcard.
     * <p>
     * A segment is also a dot segment when it is one after decoding ("%2e%2e") or without its path parameter
     * ("..;v=1"). All other segments are kept as they were sent, they are not decoded.
     *
     * @param path the path of a request, not decoded
     * @return the path without dot segments. It does not leave the root: "/../admin" is "/admin".
     */
    public static String removeDotSegments(String path) {
        if (!path.startsWith("/") || (!path.contains("/.") && !path.contains("/%2"))) {
            return path;
        }
        String[] segments = path.split("/", -1);
        List<String> kept = new ArrayList<>(segments.length);
        // segments[0] is the empty string in front of the first slash
        for (int i = 1; i < segments.length; i++) {
            String segment = segments[i];
            String name = decodedSegment(segment);
            if (name.equals(".") || name.equals("..")) {
                if (name.equals("..") && !kept.isEmpty()) {
                    kept.remove(kept.size() - 1);
                }
                if (i == segments.length - 1) {
                    // "/a/." and "/a/b/.." are the directory "/a/"
                    kept.add("");
                }
            } else {
                kept.add(segment);
            }
        }
        return "/" + String.join("/", kept);
    }

    private static String decodedSegment(String segment) {
        if (segment.indexOf('%') < 0 && segment.indexOf(';') < 0) {
            return segment;
        }
        try {
            return UrlDecode.path(segment);
        } catch (IllegalArgumentException | IndexOutOfBoundsException notDecodable) {
            return segment;
        }
    }

    public static boolean isParam(String routePart) {
        return routePart.startsWith(":");
    }

    public static boolean isSplat(String routePart) {
        return routePart.equals("*");
    }

}
