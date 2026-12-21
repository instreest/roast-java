Deploying to an external container
==================================

Instead of starting the embedded server, an application can be packaged as a WAR and deployed to a container that
supports Jakarta Servlet 6.1 (for example Jetty 12.1 EE11 or Tomcat 11). The application implements
`io.github.instreest.roast.servlet.WebApplication`, and `web.xml` maps
`io.github.instreest.roast.servlet.ApplicationFilter` with the init parameter `applicationClass`.

Dependencies
------------

roast-java depends on the Servlet API and on Jetty, because it starts the embedded server by default. In a WAR
neither is needed: the container provides the Servlet API, and Jetty is only used by the embedded server
(`io.github.instreest.roast.embeddedserver`). Leaving them in the WAR normally does no harm, containers ignore a
Servlet API jar in `WEB-INF/lib`, but they can be left out:

```xml
<dependency>
    <groupId>io.github.instreest</groupId>
    <artifactId>roast-java</artifactId>
    <version>3.0.0-SNAPSHOT</version>
    <exclusions>
        <exclusion>
            <groupId>org.eclipse.jetty</groupId>
            <artifactId>*</artifactId>
        </exclusion>
        <exclusion>
            <groupId>org.eclipse.jetty.ee11</groupId>
            <artifactId>*</artifactId>
        </exclusion>
        <exclusion>
            <groupId>org.eclipse.jetty.ee11.websocket</groupId>
            <artifactId>*</artifactId>
        </exclusion>
        <exclusion>
            <groupId>org.eclipse.jetty.http2</groupId>
            <artifactId>*</artifactId>
        </exclusion>
    </exclusions>
</dependency>
<dependency>
    <groupId>jakarta.servlet</groupId>
    <artifactId>jakarta.servlet-api</artifactId>
    <version>6.1.0</version>
    <scope>provided</scope>
</dependency>
```

The options of the embedded server (`port`, `secure`, `webSocket`, `http2`, ...) have no effect in an external
container, with or without Jetty in the WAR: configure the container instead.

Character encoding
------------------

roast-java does not configure the container. What roast-java does itself is the same as with the embedded server:

* A `String` returned by a route is written as UTF-8, and without a content type the response is
  `text/html; charset=utf-8`.
* `request.body()` is read with the charset of the request, and as UTF-8 when the request names none.

What the container does depends on its configuration. Without one, the Servlet specification makes ISO-8859-1 the
default:

* Form parameters of a request body without a charset (`request.queryParams(...)` for a posted form).
* A writer obtained from `response.raw()`.

Set both defaults to UTF-8 in the `web.xml` of the application (Servlet 4.0 and later):

```xml
<request-character-encoding>UTF-8</request-character-encoding>
<response-character-encoding>UTF-8</response-character-encoding>
```

Session cookie
--------------

`sessionCookie(...)` configures the embedded server only. In an external container the session cookie is configured
in `web.xml`; attributes such as `SameSite` are written as `<attribute>` elements (Servlet 6.0 and later):

```xml
<session-config>
    <cookie-config>
        <http-only>true</http-only>
        <secure>true</secure>
        <attribute>
            <attribute-name>SameSite</attribute-name>
            <attribute-value>Lax</attribute-value>
        </attribute>
    </cookie-config>
</session-config>
```

Cookies written with `response.cookie(name, value, CookieOptions)` work the same way in every container.
