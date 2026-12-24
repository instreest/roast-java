Templates
=========

A template route returns a model and the name of a view, and a template engine renders the page:

    get("/hello", (request, response) -> modelAndView(Map.of("message", "Hello"), "hello"), new ThymeleafTemplateEngine());

Create the engine once and use it for all routes: it caches the templates.

Engines
-------

Each engine is a module of its own. The framework itself does not depend on any of them.

| Artifact (`io.github.instreest`) | Class | View name | Model | Choose it for |
|---|---|---|---|---|
| `roast-java-template-thymeleaf` | `template.thymeleaf.ThymeleafTemplateEngine` | `hello` (without `.html`) | `Map` | HTML that designers can open in a browser |
| `roast-java-template-freemarker` | `template.freemarker.FreeMarkerTemplateEngine` | `hello.ftl` | `Map` or bean | Any kind of text, existing FreeMarker templates |
| `roast-java-template-jte` | `template.jte.JteTemplateEngine` | `hello.jte` | `Map` of the parameters, or the only parameter | Speed, and templates that the compiler checks |

    <dependency>
        <groupId>io.github.instreest</groupId>
        <artifactId>roast-java-template-thymeleaf</artifactId>
        <version>3.0.0-SNAPSHOT</version>
    </dependency>

By default the templates of Thymeleaf and FreeMarker are in the directory `templates` of the class path
(`src/main/resources/templates`). Those of jte are source code that is compiled, and by convention are in `src/main/jte`,
the default of the Gradle plugin and the Spring Boot starters of jte. Templates are UTF-8, and values are escaped for HTML. To change this, pass a configuration (FreeMarker), a template resolver or engine
(Thymeleaf), or an engine (jte) to the constructor.

Do not take the name of the view from the request. It selects the file that is rendered.

### Changing templates while developing

FreeMarker looks for changes every few seconds. Thymeleaf caches a template for an hour; use an uncached resolver
during development:

    var resolver = new FileTemplateResolver();
    resolver.setPrefix("src/main/resources/templates/");
    resolver.setSuffix(".html");
    resolver.setCacheable(false);
    var engine = new ThymeleafTemplateEngine(resolver);

### jte

During development, compile the templates when they are used. This needs a JDK and the additional dependency `gg.jte:jte`
in the same version as `gg.jte:jte-runtime`:

    var engine = JteTemplateEngine.fromDirectory(Path.of("src/main/jte"));

For production, let the build compile them, so that a mistake in a template fails the build:

    <plugin>
        <groupId>gg.jte</groupId>
        <artifactId>jte-maven-plugin</artifactId>
        <version>3.2.5</version>
        <configuration>
            <sourceDirectory>${project.basedir}/src/main/jte</sourceDirectory>
            <targetDirectory>${project.build.outputDirectory}</targetDirectory>
            <contentType>Html</contentType>
            <binaryStaticContent>true</binaryStaticContent>
        </configuration>
        <executions>
            <execution>
                <phase>process-classes</phase>
                <goals>
                    <goal>precompile</goal>
                </goals>
            </execution>
        </executions>
    </plugin>

and use

    var engine = JteTemplateEngine.precompiled();

How a page is sent
------------------

These engines extend `BufferedTemplateEngine`: they write the page as UTF-8 into a buffer that is sent as it is. Spark
built a `String`, which was then encoded and copied.

The page is not sent while it is being rendered. If the template fails, the client gets the error page and the status
500 instead of half a page, and `after` filters can still set headers, read `response.body()` and replace the page. Only
a filter that reads the body has it converted to a `String`.

`engine.render(modelAndView)` returns the page as a `String`, e.g. for a mail.

Other engines
-------------

To use another engine, extend `TemplateEngine` and return a `String`, as in Spark, or extend `BufferedTemplateEngine` if
the engine can write to a `java.io.Writer`:

    public class MyTemplateEngine extends BufferedTemplateEngine {
        @Override
        protected void render(ModelAndView modelAndView, TemplateOutput output) throws IOException {
            myEngine.process(modelAndView.getViewName(), modelAndView.getModel(), output);
        }
    }

Write to the `TemplateOutput` directly. An `OutputStreamWriter` in between can make it slower than a `String`.
