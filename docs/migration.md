Migrating from Spark to roast-java
==================================

roast-java is a fork of [Spark](https://github.com/perwendel/spark) 2.9.4. The API is the same, the
platform and the names are not:

| | Spark 2.9.4 | roast-java |
|---|---|---|
| Servlet API | Java Servlet 3.1 (`javax.servlet`) | Jakarta Servlet 6.1 (`jakarta.servlet`, Jakarta EE 11) |
| Embedded server | Jetty 9.4 | Jetty 12.1 (EE11) |
| Java | 8+ | 25+ |
| Maven coordinates | `com.sparkjava:spark-core` | `io.github.instreest:roast-java` |
| Java package | `spark` | `io.github.instreest.roast` |

What changes for an application
-------------------------------

* Java 25 or newer is required, to build and to run.
* The classes moved from the package `spark` to `io.github.instreest.roast`. Replace `spark.` with
  `io.github.instreest.roast.` in imports and in configuration such as the `filter-class` in `web.xml`. roast-java and
  the original Spark can therefore be on the same class path.
* The classes that carried the name of the original project were renamed, all other class names are unchanged:

  | Spark 2.9.4 | roast-java |
  |---|---|
  | `spark.Spark` | `io.github.instreest.roast.Roast` |
  | `spark.servlet.SparkFilter` | `io.github.instreest.roast.servlet.ApplicationFilter` |
  | `spark.servlet.SparkApplication` | `io.github.instreest.roast.servlet.WebApplication` |
  | `spark.utils.SparkUtils` | `io.github.instreest.roast.utils.RouteUtils` |
  | `Service.SPARK_DEFAULT_PORT` | `Service.DEFAULT_PORT` |

  E.g. `import static spark.Spark.*;` becomes `import static io.github.instreest.roast.Roast.*;`.
* The embedded server handles requests on virtual threads by default, see [Java 25 features](./java-25.md). Code that
  relies on a bounded thread pool or on thread locals of pooled threads has to be reviewed, or virtual threads have to
  be switched off with `virtualThreads(false)`.
* Replace `javax.servlet.*` imports with `jakarta.servlet.*` (e.g. when using `request.raw()`, `response.raw()` or
  `MultipartConfigElement`). When deploying to an external container with `io.github.instreest.roast.servlet.ApplicationFilter`, the container
  has to support Jakarta Servlet 6.1 (e.g. Jetty 12.1 EE11).
* WebSocket handlers use the Jetty 12 WebSocket API: `@OnWebSocketConnect` is now `@OnWebSocketOpen`,
  `WebSocketListener`/`WebSocketAdapter` are now `Session.Listener`/`Session.Listener.Abstract`, and messages are sent
  with `session.sendText(text, Callback.NOOP)` instead of `session.getRemote().sendString(text)`.
* Custom embedded servers: `io.github.instreest.roast.embeddedserver.jetty.JettyHandler` is now a Jetty
  `org.eclipse.jetty.ee11.servlet.ServletContextHandler`, and `JettyServerFactory` returns a Jetty 12 `Server`.
  Classes that do not depend on Jetty are no longer in its package: `HttpRequestWrapper` is in
  `io.github.instreest.roast.http.matching`, `WebSocketHandlerWrapper` and its implementations are in
  `io.github.instreest.roast.embeddedserver.websocket`.
* With Jetty 12, key store and trust store files passed to `secure(...)` must exist when the server starts.
* Requests whose path contains an encoded slash (`%2F`) are rejected with `400 Bad Request`, as Jakarta Servlet 6
  requires for ambiguous URIs. Pass such values as query parameters or in the request body instead.
* HTTPS: requests whose host name does not match the served certificate are rejected with `400 Invalid SNI`
  (the Jetty default). The certificate has to cover every host name (subject alternative names) the server is
  reached by.
* The headers of reverse proxies (`Forwarded`, `X-Forwarded-For`, `X-Forwarded-Proto`, `X-Forwarded-Host`, ...) are
  no longer trusted by default, because any client can send them: `request.ip()`, `request.scheme()`,
  `request.host()` and the `Secure` flag of the session cookie now describe the actual connection. Behind a reverse
  proxy that sets these headers, call `trustForwardHeaders()` before the first route is declared.
* Responses no longer carry a `Server` header, and errors that are answered before a route is reached (for example
  `400 Bad Request`) get a minimal error page instead of the error page of Jetty.
* Idle connections are closed after 30 seconds (the Jetty default) instead of one hour.
* `stop()` lets the requests that are being handled complete, for up to 30 seconds, and the server is stopped the
  same way when the JVM is shut down. `stopTimeout(Duration.ZERO)` restores the immediate stop. A stop that fails
  is logged; it no longer exits the JVM.
* A route or filter that calls `System.exit` now delays the exit of the JVM by the stop timeout, because the server
  waits for that request, which can never complete. Call `stop()` in the route instead, see
  [Stopping](./embedded-server.md#stopping).
* With `secure(...)`, HTTP/2 is offered in addition to HTTP/1.1. `http2(false)` switches it off.
* Request bodies and form parameters without a charset are read as UTF-8, and a writer obtained from
  `response.raw()` writes UTF-8.

  These defaults of the embedded server are described in [The embedded server](./embedded-server.md).
* `response.redirect(location, status)` sends an empty response with that status and the `Location` header. It used
  to send an error page as the body, together with `Cache-Control: must-revalidate,no-cache,no-store`.
  The status is passed to the container as it is. With a status that is not 3xx, Jetty, and so the embedded server,
  rejects the call and the request is answered with `500`; other containers may accept it. Spark accepted any
  status. For a response such as `201 Created`, use `response.status(201)` and `response.header("Location", ...)`.
* A plus sign in a path is a plus sign: `request.splat()` no longer turns `+` into a space, and neither do path
  parameters and `request.pathInfo()` when the application is deployed with `ApplicationFilter`. Path parameters
  with the embedded server already behaved this way. A space in a path is written `%20`.
* Filters and routes are matched against the path that `request.pathInfo()` returns: decoded, and without `.` and
  `..` segments. A literal part of the path of a route or a filter therefore also matches a request that
  percent-encodes its characters or adds a path parameter to it, and `/x/../protected/y` is `/protected/y`:

  | Declared | Also matches |
  |---|---|
  | `get("/café", ...)`, `get("/hello world", ...)` | `/caf%C3%A9`, `/hello%20world` (`404` with the embedded server of Spark) |
  | `before("/protected/*", ...)` | `/prot%65cted/x`, `/protected;v=1/x`, `/x/../protected/y` |

  Spark compared the path as it was sent. Such a request skipped the filter and could still be answered by a route
  with a parameter or a wildcard, e.g. `get("/:section/x", ...)`. Values of path parameters and of `request.splat()`
  no longer contain `.` or `..` segments.
* The body that a route, a filter or `halt(...)` produces is sent with a `Content-Length` header when it fits into
  the output buffer of the container (32 KiB by default with the embedded server), like a body that is written to
  `response.raw()` and not flushed. Spark flushed every body, which made it a chunked response
  (`Transfer-Encoding: chunked`) however small it was. Larger bodies are still sent in chunks.
* Routes and filters are looked up in an index of their paths, so that the time to find them no longer grows with
  the number of routes. Nothing changes in which of them match and in their order: the route that was declared
  first is chosen, and filters run in the order of their declaration.
* `request.queryParamsSafe(name)` returns the Base64 form (URL-safe alphabet) of the value in routes and filters, as
  its name and Javadoc promise. In Spark it returned the value unchanged there.
* The session cookie of the embedded server is `SameSite=Lax` in addition to `HttpOnly`: it is no longer sent with
  requests that another site makes on behalf of the user. `sessionCookie(CookieOptions)` changes the attributes, see
  [Cookies](./cookies.md).
* The `response.cookie(...)` overloads with five or more positional parameters are deprecated. Use
  `response.cookie(name, value, CookieOptions)`, which can also set `SameSite`.
* `response.header(name, int)`, `response.header(name, Date)`, `response.header(name, Instant)` and
  `response.cookie(name, value, maxAge, secured, httpOnly)` work in routes and filters. In Spark they threw a
  `NullPointerException` there.
* File uploads no longer need the request attribute `org.eclipse.jetty.multipartConfig`. Enable multipart requests
  once with `multipart(MultipartOptions.create())` and read the files with `request.part(name)`, see
  [File uploads](./uploads.md).
* `webSocket(path, ...)` also accepts endpoints of Jakarta WebSocket (`@ServerEndpoint`, `Endpoint`), which are not
  tied to Jetty. Handlers of the Jetty WebSocket API keep working, see [Web sockets](./websockets.md).
* The template engines of [spark-template-engines](https://github.com/perwendel/spark-template-engines) do not work with
  roast-java. There are modules for Thymeleaf, FreeMarker and jte, see [Templates](./templates.md). For the other engines,
  move the engine class into the application; one that extends `TemplateEngine` and returns a `String` only needs the new
  imports. Differences of the modules:

  | Spark | roast-java |
  |---|---|
  | `spark.template.freemarker.FreeMarkerEngine` | `io.github.instreest.roast.template.freemarker.FreeMarkerTemplateEngine` |
  | FreeMarker templates in the package of the engine (`spark/template/freemarker`) | in `templates`, like Thymeleaf |
  | FreeMarker values not escaped | escaped for HTML; use `?no_esc` for HTML that is trusted |
  | `FreeMarkerEngine.setConfiguration(...)` | the constructor |
  | `ThymeleafTemplateEngine.render(modelAndView, locale)` | override `locale(modelAndView)` |
* API that was deprecated in Spark was removed:

  | Removed | Use instead |
  |---|---|
  | `Roast.setPort(int)`, `Roast.setIpAddress(String)`, `Roast.setSecure(...)` | `port(int)`, `ipAddress(String)`, `secure(...)` |
  | `HaltException.getStatusCode()`, `HaltException.getBody()` | `statusCode()`, `body()` |
  | `Routable.addRoute(String, RouteImpl)`, `Routable.addFilter(String, FilterImpl)` | the methods that take an `HttpMethod` |
  | `Routes.add(String, String, Object)`, `route.SimpleRouteMatcher` | `Routes.add(HttpMethod, RouteImpl)`, `Routes.add(HttpMethod, FilterImpl)` |
  | `ExceptionMapper.getInstance()` | `ExceptionMapper.getServletInstance()` |
  | `ApplicationFilter.getApplication(FilterConfig)` | `getApplications(FilterConfig)`, `getApplication(String)` |
  | `EmbeddedServers.create(...)` and `EmbeddedServerFactory.create(...)` without an `ExceptionMapper` | the methods that take an `ExceptionMapper` |
  | `staticfiles.StaticFilesFolder` | no replacement, it was not used |
* The helper classes in `io.github.instreest.roast.utils` are internal. `IOUtils` was removed, as were the members of
  the other helpers that nothing used; the JDK does the same (`InputStream.readAllBytes()`,
  `InputStream.transferTo(...)`, `new String(bytes, charset)`).
* Maven: the coordinates are `io.github.instreest:roast-java` (see the [README](../README.md)), and `jetty-ee11-webapp` is no longer a
  transitive dependency; declare it yourself if you use Jetty's `WebAppContext`.
