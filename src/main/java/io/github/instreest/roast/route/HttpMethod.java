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
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast"; the method of
 * a request is found by its name as it is sent, in upper case (ofRequest; the Spark fork
 * https://github.com/nmondal/spark-11, Apache License 2.0, looks it up the same way).
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.route;

import java.util.HashMap;
import java.util.Locale;

/**
 * @author Per Wendel
 */
public enum HttpMethod {
    get, post, put, patch, delete, head, trace, connect, options, before, after, afterafter, unsupported;

    private static HashMap<String, HttpMethod> methods = new HashMap<>();

    /** The methods by their name in upper case and in lower case. */
    private static final HashMap<String, HttpMethod> REQUEST_METHODS = new HashMap<>();

    static {
        for (HttpMethod method : values()) {
            methods.put(method.toString(), method);
            REQUEST_METHODS.put(method.toString(), method);
            REQUEST_METHODS.put(method.toString().toUpperCase(Locale.ROOT), method);
        }
    }

    /**
     * Gets the HttpMethod corresponding to the provided string. If no corresponding method can be found
     * {@link io.github.instreest.roast.route.HttpMethod#unsupported} will be returned.
     *
     * @param methodStr The string containing HTTP method name
     * @return          The HttpMethod corresponding to the provided string
     */
    public static HttpMethod get(String methodStr) {
        HttpMethod method = methods.get(methodStr);
        return method != null ? method : unsupported;
    }

    /**
     * Gets the HttpMethod for the method of a request ("GET"). The case of the name is ignored, but a name in
     * upper case, as HTTP defines the methods, or in lower case is found without converting it.
     *
     * @param requestMethod the method of a request, in any case
     * @return the HttpMethod, or {@link io.github.instreest.roast.route.HttpMethod#unsupported}
     */
    public static HttpMethod ofRequest(String requestMethod) {
        HttpMethod method = REQUEST_METHODS.get(requestMethod);
        if (method != null) {
            return method;
        }
        // Not the language of the JVM: in Turkish the lower case of "OPTIONS" is not "options"
        return get(requestMethod.toLowerCase(Locale.ROOT));
    }
}
