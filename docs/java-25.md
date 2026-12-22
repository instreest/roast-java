Java 25 features
================

roast-java requires Java 25. This page describes how it uses, or works with, what Java 25 offers.

Virtual threads
---------------

The embedded server handles every request on its own virtual thread. This is the default, nothing has to be configured.
Blocking code in a route (JDBC, HTTP calls, `Thread.sleep`) no longer occupies a platform thread, and since Java 24 a
virtual thread is not pinned inside `synchronized` either.

What changes compared to a thread pool:

* The number of requests handled at the same time is not limited by the thread pool any more. `threadPool(max, min,
  idleTimeout)` still configures the platform threads the server uses for its internal work (accepting and selecting
  connections). Limit access to scarce resources where they are used, e.g. with a connection pool or a `Semaphore`.
* Virtual threads are not reused. Do not cache expensive objects in a `ThreadLocal`.

To handle requests on the platform threads of the thread pool instead, switch virtual threads off before the first
route is mapped:

```java
import static io.github.instreest.roast.Roast.*;

public class PlatformThreads {
    public static void main(String[] args) {
        virtualThreads(false);
        get("/hello", (request, response) -> "Hello World!");
    }
}
```

A thread pool passed to `EmbeddedJettyFactory.withThreadPool(...)` is used as it is.

Compact source files
--------------------

An application can be written as a compact source file (JEP 512): no class declaration and an instance `main` method.

```java
import static io.github.instreest.roast.Roast.*;

void main() {
    get("/hello", (request, response) -> "Hello World!");
}
```

Saved as `HelloWorld.java`, it can be started without compiling it first, with roast-java and its dependencies on the
class path:

    java -cp "libs/*" HelloWorld.java

A compact source file can not have a `package` statement. See `roast-java/src/test/java/HelloWorldCompact.java` for the
example that is run by the tests.

Compact object headers
----------------------

Compact object headers (JEP 519) shrink the header of every object from 12 to 8 bytes, which reduces heap usage. This
is an option of the JVM, so it is enabled where the application is started, not in roast-java:

    java -XX:+UseCompactObjectHeaders -jar application.jar

roast-java is tested with this option. To run the tests of roast-java with compact object headers:

    ./mvnw -Pcompact-object-headers verify
