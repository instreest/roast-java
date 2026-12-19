/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.utils;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collection;

import static org.junit.Assert.*;

public class MimeParseTest {

    @Test
    public void testBestMatch() throws Exception {

        final String header = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";

        Collection<String> supported = Arrays.asList("application/xml", "text/html");

        assertEquals("bestMatch should return the supported mime type with the highest quality factor" +
                        "because it is preferred mime type as indicated in the HTTP header",
                "text/html", MimeParse.bestMatch(supported, header));

    }

    @Test
    public void testBestMatch_whenSupportedIsLowQualityFactor() throws Exception {

        final String header = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";

        Collection<String> supported = Arrays.asList("application/json");

        assertEquals("bestMatch should return the mime type even if it is not included in the supported" +
                        "mime types because it is considered by the */* all media type specified in the Accept" +
                        "Header",
                "application/json", MimeParse.bestMatch(supported, header));

    }

}