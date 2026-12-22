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
package io.github.instreest.roast.debug;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import jakarta.servlet.http.HttpServletRequest;

import io.github.instreest.roast.Request;

/**
 * The HTML of the debug screen. Has no scripts and loads nothing, and everything it shows is escaped.
 */
final class DebugPage {

    static final String MASK = "(hidden)";

    /** Headers and parameters with one of these in their name are not shown: pages end up in screenshots and issues. */
    private static final List<String> SENSITIVE_NAMES = List.of(
        "authorization", "cookie", "passw", "pwd", "secret", "token", "session", "csrf", "xsrf", "api-key", "apikey",
        "api_key", "credential");

    private static final String STYLE = """
        body{font:15px/1.5 system-ui,sans-serif;margin:0;color:#1f2328;background:#f6f8fa}
        header{background:#a40e26;color:#fff;padding:1.2rem 2rem}
        h1{font-size:1.3rem;margin:0;overflow-wrap:anywhere}header p{margin:.4rem 0 0;white-space:pre-wrap;overflow-wrap:anywhere}
        main{padding:1rem 2rem}section{background:#fff;border:1px solid #d1d9e0;border-radius:6px;margin:0 0 1rem;padding:1rem}
        h2{font-size:1.05rem;margin:0 0 .6rem;overflow-wrap:anywhere}
        pre,code,summary{font-family:ui-monospace,Consolas,monospace;font-size:13px}
        pre{margin:.3rem 0 .8rem;overflow-x:auto;background:#f6f8fa;border-radius:4px}pre span{display:block;padding:0 .6rem}
        pre .failed{background:#ffd8d3}pre i{color:#59636e;font-style:normal;user-select:none}
        details{border-top:1px solid #eaeef2;padding:.2rem 0}.frame{border-top:1px solid #eaeef2;padding:.2rem 0 .2rem 1rem;color:#59636e}
        summary{cursor:pointer;font-weight:600}.message{white-space:pre-wrap;overflow-wrap:anywhere}
        table{border-collapse:collapse;width:100%}th,td{text-align:left;vertical-align:top;padding:.25rem .6rem;border-top:1px solid #eaeef2;overflow-wrap:anywhere}
        th{width:14rem;font-weight:600}
        """;

    private final SourceFinder sources;
    private final StringBuilder html = new StringBuilder(16_384);

    DebugPage(SourceFinder sources) {
        this.sources = sources;
    }

    String render(Exception exception, Request request) {
        html.append("<!DOCTYPE html>\n<html lang=\"en\"><head><meta charset=\"utf-8\"><title>")
            .append(escape(exception.getClass().getSimpleName())).append("</title><style>").append(STYLE)
            .append("</style></head><body><header><h1>").append(escape(exception.getClass().getName())).append("</h1>");
        if (exception.getMessage() != null) {
            html.append("<p>").append(escape(exception.getMessage())).append("</p>");
        }
        html.append("</header><main>");

        Set<Throwable> shown = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = exception; cause != null && shown.add(cause); cause = cause.getCause()) {
            appendThrowable(cause == exception ? "Stack trace" : "Caused by " + cause.getClass().getName(),
                            cause, cause != exception);
        }
        appendRequest(request);
        return html.append("</main></body></html>").toString();
    }

    private void appendThrowable(String title, Throwable throwable, boolean withMessage) {
        html.append("<section><h2>").append(escape(title)).append("</h2>");
        if (withMessage && throwable.getMessage() != null) {
            html.append("<p class=\"message\">").append(escape(throwable.getMessage())).append("</p>");
        }
        boolean open = true; // the first line of the application is what one wants to see
        for (StackTraceElement element : throwable.getStackTrace()) {
            SourceFinder.Snippet snippet = sources.find(element);
            if (snippet == null) {
                html.append("<div class=\"frame\"><code>").append(escape(element.toString())).append("</code></div>");
            } else {
                html.append(open ? "<details open><summary>" : "<details><summary>")
                    .append(escape(element.toString())).append("</summary><code>").append(escape(snippet.file().toString()))
                    .append("</code>");
                appendSnippet(snippet, element.getLineNumber());
                html.append("</details>");
                open = false;
            }
        }
        html.append("</section>");
    }

    private void appendSnippet(SourceFinder.Snippet snippet, int failedLine) {
        html.append("<pre>");
        int number = snippet.firstLine();
        for (String line : snippet.lines()) {
            html.append(number == failedLine ? "<span class=\"failed\"><i>" : "<span><i>")
                .append(String.format(Locale.ROOT, "%5d  ", number)).append("</i>").append(escape(line)).append("</span>");
            number++;
        }
        html.append("</pre>");
    }

    private void appendRequest(Request request) {
        HttpServletRequest raw = request.raw();
        Map<String, String> general = new LinkedHashMap<>();
        general.put("Method", raw.getMethod());
        general.put("Path", request.pathInfo());
        general.put("Route", request.matchedPath());
        general.put("Protocol", raw.getProtocol());
        appendTable("Request", general);

        appendTable("Path parameters", masked(request.params()));

        Map<String, String> parameters = new TreeMap<>();
        try {
            raw.getParameterMap().forEach((name, values) -> parameters.put(name, String.join(", ", values)));
        } catch (RuntimeException e) {
            // The body of the request may be what the route has failed on
            parameters.put("(not readable)", e.toString());
        }
        appendTable("Query and form parameters", masked(parameters));

        Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : Collections.list(raw.getHeaderNames())) {
            headers.put(name, String.join(", ", Collections.list(raw.getHeaders(name))));
        }
        appendTable("Headers", masked(headers));
    }

    private static Map<String, String> masked(Map<String, String> values) {
        Map<String, String> masked = new LinkedHashMap<>();
        values.forEach((name, value) -> masked.put(name, isSensitive(name) ? MASK : value));
        return masked;
    }

    static boolean isSensitive(String name) {
        String lowerCase = name.toLowerCase(Locale.ROOT);
        return SENSITIVE_NAMES.stream().anyMatch(lowerCase::contains);
    }

    private void appendTable(String title, Map<String, String> values) {
        List<String> rows = new ArrayList<>();
        values.forEach((name, value) -> {
            if (value != null) {
                rows.add("<tr><th>" + escape(name) + "</th><td>" + escape(value) + "</td></tr>");
            }
        });
        if (!rows.isEmpty()) {
            html.append("<section><h2>").append(title).append("</h2><table>");
            rows.forEach(html::append);
            html.append("</table></section>");
        }
    }

    static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(c);
            }
        }
        return escaped.toString();
    }
}
