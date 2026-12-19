/*
 * This file was added by the roast-java fork of Spark (https://github.com/perwendel/spark) in 2026.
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
package io.github.instreest.roast.embeddedserver.jetty;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import org.eclipse.jetty.http.HttpFields;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.http.HttpStatus;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.handler.ErrorHandler;
import org.eclipse.jetty.util.Callback;

import io.github.instreest.roast.CustomErrorPages;

/**
 * Writes the error pages for errors that are answered by Jetty and not by a route, for example a malformed request.
 * <p>
 * The pages have the format of the default error pages of the framework. Unlike the error pages of Jetty they name
 * neither the server nor its version, and they never contain a message or a stack trace.
 */
final class PlainErrorHandler extends ErrorHandler {

    private static final String CONTENT_TYPE = "text/html;charset=utf-8";

    @Override
    protected void generateResponse(Request request,
                                    Response response,
                                    int code,
                                    String message,
                                    Throwable cause,
                                    Callback callback) {
        response.getHeaders().put(HttpHeader.CONTENT_TYPE, CONTENT_TYPE);
        response.write(true, page(code), callback);
    }

    /**
     * Called for requests that could not even be parsed, so there is no request to pass to
     * {@link #generateResponse}.
     */
    @Override
    public ByteBuffer badMessageError(int status, String reason, HttpFields.Mutable fields) {
        fields.put(HttpHeader.CONTENT_TYPE, CONTENT_TYPE);
        return page(status);
    }

    static ByteBuffer page(int status) {
        return StandardCharsets.UTF_8.encode(html(status));
    }

    static String html(int status) {
        return switch (status) {
            case HttpStatus.NOT_FOUND_404 -> CustomErrorPages.NOT_FOUND;
            case HttpStatus.INTERNAL_SERVER_ERROR_500 -> CustomErrorPages.INTERNAL_ERROR;
            default -> {
                String reason = HttpStatus.getMessage(status);
                yield "<html><body><h2>" + status + (reason == null ? "" : " " + reason) + "</h2></body></html>";
            }
        };
    }
}
