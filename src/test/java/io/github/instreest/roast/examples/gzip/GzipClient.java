/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.examples.gzip;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.GZIPInputStream;

import io.github.instreest.roast.utils.IOUtils;

/**
 * Created by Per Wendel on 2015-11-24.
 */
public class GzipClient {

    public static String getAndDecompress(String url) throws Exception {
        InputStream compressed = get(url);
        GZIPInputStream gzipInputStream = new GZIPInputStream(compressed);
        String decompressed = IOUtils.toString(gzipInputStream);
        return decompressed;
    }

    public static InputStream get(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.addRequestProperty("Accept-Encoding", "gzip");
        connection.connect();

        return (InputStream) connection.getInputStream();
    }

}
