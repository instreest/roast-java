The embedded server
===================

roast-java starts an embedded Jetty 12 server. This page describes how that server is set up by default and what
can be changed. All the options below have to be set before the first route is declared.

Reverse proxies
---------------

The headers a reverse proxy adds (`Forwarded`, `X-Forwarded-For`, `X-Forwarded-Proto`, `X-Forwarded-Host`, ...) are
ignored by default: any client can send them, so trusting them would let a client fake its address, the host and
the scheme of the request.

Behind a reverse proxy that sets or removes these headers on every request, and that cannot be bypassed, enable them:

```java
trustForwardHeaders();
```

`request.ip()`, `request.scheme()`, `request.host()` and the `Secure` flag of the session cookie then describe the
request as the proxy received it.

Information about the server
----------------------------

Responses do not carry a `Server` or `X-Powered-By` header. Errors that are answered before a route is reached (a
malformed request, an ambiguous path, an unsupported HTTP version, ...) get a minimal page in the format of the
default error pages, `<html><body><h2>400 Bad Request</h2></body></html>`, without the name or version of the
server and without a stack trace.

Timeouts
--------

A connection without traffic is closed after 30 seconds (the Jetty default). Web sockets have their own idle
timeout, see `webSocketIdleTimeoutMillis`.

Stopping
--------

The server stops gracefully, when `stop()` is called and when the JVM is shut down (SIGTERM, Ctrl+C): it no longer
accepts connections, and the requests that are being handled get up to 30 seconds to complete. Requests that have
not completed by then are aborted. Open web sockets are closed and do not delay the stop.

```java
stopTimeout(Duration.ofSeconds(10));   // wait up to 10 seconds
stopTimeout(Duration.ZERO);            // stop at once, and do not stop when the JVM is shut down
```

Do not call `System.exit` in a route or a filter. The JVM waits for the server to stop, and the server waits for the
request that called `System.exit`, which can never complete: the JVM only exits when the stop timeout has passed.
Call `stop()` instead. It returns at once, the response of the request is still sent, and the JVM exits when the
server has stopped, unless other threads of the application keep it alive. An application that needs an exit code
calls `System.exit` on a thread of its own:

```java
get("/quit", (request, response) -> {
    stop();
    new Thread(() -> {
        awaitStop();
        System.exit(0);
    }).start();
    return "Bye";
});
```

TLS
---

`secure(...)` takes the files of a keystore and a truststore, or an `SSLContext` of the JDK:

```java
secure("keystore.p12", "password", null, null);
```

```java
char[] password = "password".toCharArray();
KeyStore keyStore = KeyStore.getInstance(new File("keystore.p12"), password);
KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
keys.init(keyStore, password);
SSLContext sslContext = SSLContext.getInstance("TLS");
sslContext.init(keys.getKeyManagers(), null, null);

secure(sslContext);
```

The files are enough for one keystore. Use an `SSLContext` for everything else: keys that are not in a file, several
certificates, or certificates that are renewed while the server is running are a matter of its key managers.
`secure(sslContext, true)` requires a client certificate that the context trusts.

The JDK does the encryption and negotiates the protocol. The protocol versions and cipher suites are the ones the JDK
enables, except for old ones that Jetty excludes; `jdk.tls.disabledAlgorithms` in the `java.security` file of the JDK
disables more. With both variants a request whose host is not covered by the certificate is answered with `400`.

HTTP/2
------

With `secure(...)` the server offers HTTP/2 and HTTP/1.1; the client chooses during the TLS handshake (ALPN).
Clients that do not support HTTP/2 keep using HTTP/1.1. To only offer HTTP/1.1:

```java
http2(false);
```

Connections that are not secured always use HTTP/1.1. HTTP/2 without TLS (h2c) is not offered.

The JDK has an HTTP/2 client but no HTTP/2 server, so HTTP/2 is provided by Jetty. It needs the `jetty-http2-server`
and `jetty-alpn-java-server` modules, which roast-java depends on. When they are excluded, or when a single jar was
built from the dependencies without merging the `META-INF/services` files, Jetty does not find its ALPN
implementation. The server then logs a warning and only offers HTTP/1.1.

Character encoding
------------------

Text is UTF-8 unless stated otherwise:

* A `String` returned by a route is written as UTF-8. Without a content type the response is
  `text/html;charset=utf-8`; a content type set by the application is sent as it is, so add the charset yourself
  where a client needs it (`response.type("text/plain;charset=utf-8")`).
* Request bodies and form parameters without a charset are read as UTF-8.
* A writer obtained from `response.raw()` writes UTF-8 and adds the charset to the content type.

For an application that is deployed to an external container, see
[Deploying to an external container](./external-container.md).

Virtual threads
---------------

See [Java 25 features](./java-25.md).
