/*
 * Copyright 2015 - Per Wendel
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
 * by the roast-java fork in 2026: migration to Jakarta Servlet 6.1 (jakarta.servlet), Jetty 12.1 (EE11)
 * and Java 25, and move from the package "spark" to "io.github.instreest.roast"; the headers of the request
 * are only read when the response can be compressed, and without copying them (as the Spark fork
 * https://github.com/nmondal/spark-11 does, Apache License 2.0).
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.utils;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Enumeration;
import java.util.zip.GZIPOutputStream;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * GZIP utility class.
 *
 * @author Edward Raff
 * @author Per Wendel
 */
public class GzipUtils {

    private static final String ACCEPT_ENCODING = "Accept-Encoding";
    private static final String CONTENT_ENCODING = "Content-Encoding";

    private static final String GZIP = "gzip";

    // Hide constructor
    private GzipUtils() {

    }

    /**
     * Checks if the HTTP request/response accepts and wants GZIP and i that case wraps the response output stream in a
     * {@link java.util.zip.GZIPOutputStream}.
     *
     * @param httpRequest        the HTTP servlet request.
     * @param httpResponse       the HTTP servlet response.
     * @param requireWantsHeader if wants header is required
     * @return if accepted and wanted a {@link java.util.zip.GZIPOutputStream} otherwise the unchanged response
     * output stream.
     * @throws IOException in case of IO error.
     */
    public static OutputStream checkAndWrap(HttpServletRequest httpRequest,
                                            HttpServletResponse httpResponse,
                                            boolean requireWantsHeader) throws
                                                                        IOException {
        OutputStream responseStream = httpResponse.getOutputStream();

        // GZIP Support handled here. First we must ensure that we want to use gzip, and that the client supports gzip
        boolean wantGzip = httpResponse.getHeaders(CONTENT_ENCODING).contains(GZIP);
        if (requireWantsHeader && !wantGzip) {
            // The usual case of a route: nothing asked for GZIP, so it does not matter what the client accepts
            return responseStream;
        }
        if (!acceptsGzip(httpRequest)) {
            return responseStream;
        }
        if (!wantGzip) {
            httpResponse.setHeader(CONTENT_ENCODING, GZIP);
        }
        return new GZIPOutputStream(responseStream, true);
    }

    private static boolean acceptsGzip(HttpServletRequest httpRequest) {
        Enumeration<String> values = httpRequest.getHeaders(ACCEPT_ENCODING);
        while (values != null && values.hasMoreElements()) {
            String value = values.nextElement();
            if (value != null && value.contains(GZIP)) {
                return true;
            }
        }
        return false;
    }

}
