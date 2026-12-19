/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-web fork in 2026: move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.examples.templateview;

import java.util.HashMap;
import java.util.Map;

import static io.github.instreest.roast.Spark.get;
import static io.github.instreest.roast.Spark.modelAndView;

public class FreeMarkerExample {

    public static void main(String args[]) {

        get("/hello", (request, response) -> {
            Map<String, Object> attributes = new HashMap<>();
            attributes.put("message", "Hello FreeMarker World");

            // The hello.ftl file is located in directory:
            // src/test/resources/io/github/instreest/roast/examples/templateview/freemarker
            return modelAndView(attributes, "hello.ftl");
        }, new FreeMarkerTemplateEngine());

    }

}