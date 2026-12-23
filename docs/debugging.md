Debug screen
============

While you develop, the module `roast-java-debug` shows an exception in the browser: the stack trace with the source
around each line of your project, the causes, and the request. It is a separate dependency:

    <dependency>
        <groupId>io.github.instreest</groupId>
        <artifactId>roast-java-debug</artifactId>
        <version>3.0.0-SNAPSHOT</version>
    </dependency>

Nothing has to be changed in the application.

When it is enabled
------------------

| The application is started with | Debug screen |
|---|---|
| "Debug" in an IDE (Eclipse, IntelliJ IDEA, VS Code) | on |
| "Run" in an IDE, `java -jar` | off |
| Remote debugging (`-agentlib:jdwp=...,server=y`) | off |
| `-Droast.debug=true` | on |
| `-Droast.debug=false` | off, also when debugging in an IDE |

An IDE starts the application with options that make the JVM connect to the IDE, which is how the module recognises it.
With remote debugging the JVM waits for a debugger instead. This is also done on servers, so it does not enable the
screen. Some tools use it to debug locally too, such as `mvnDebug`, Gradle's `--debug-jvm` and applications in a
container; use `-Droast.debug=true` there.

The log has a warning when the screen is enabled.

What it is shown for
--------------------

The screen is shown for an `Exception` that a route or filter throws and that no `exception(...)` handler takes care of.
It replaces the page set with `internalServerError(...)`. The response keeps the status 500.

The ordinary response is sent instead if one of these does not apply:

- The browser is on the computer the application runs on, and uses `localhost` or a loopback address such as
  `127.0.0.1`. This is also required with `-Droast.debug=true`. Through a port published by a container the
  request comes from another address, so the screen is not shown there.
- The request has not been passed on by a proxy (it has no `Forwarded`, `X-Forwarded-*`, `Via` or `X-Real-IP` header).
- The client asks for HTML (`Accept: text/html`), as browsers do when they open a page.

The values of headers and parameters are hidden if the name suggests a secret, such as `Cookie`, `Authorization`,
`password` or `token`. This does not cover everything: exception messages and the source are shown as they are, so have
a look before you share a screenshot.

The source is found for classes that are loaded from a directory of the project, as an IDE, Maven and Gradle do it, and
for `java HelloWorld.java`.

Leave the module out of what you deploy. For a Maven project, one way is to add the dependency in a profile that is only
active during development.

Writing your own
----------------

The core only has an extension point: implementations of `UnhandledExceptionPage` are loaded with the `ServiceLoader`. To
use one, name it in `META-INF/services/io.github.instreest.roast.UnhandledExceptionPage`. If there are several, the first
one that returns a page is used.
