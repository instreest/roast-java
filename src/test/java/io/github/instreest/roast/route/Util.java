/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.route;

import java.util.List;

public class Util {

    public static boolean equals(List<RouteEntry> routes, List<RouteEntry> expectedRoutes) {
        if (routes.size() != expectedRoutes.size()) {
            return false;
        }
        for (int i = 0; i < routes.size(); i++) {
            if (!routes.get(i).acceptedType.equals(expectedRoutes.get(i).acceptedType)) {
                return false;
            }
            if (!routes.get(i).httpMethod.equals(expectedRoutes.get(i).httpMethod)) {
                return false;
            }
            if (!routes.get(i).path.equals(expectedRoutes.get(i).path)) {
                return false;
            }
            if (!routes.get(i).target.equals(expectedRoutes.get(i).target)) {
                return false;
            }
        }
        return true;
    }
}
