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
package io.github.instreest.roast;

import java.nio.file.Path;

import jakarta.servlet.MultipartConfigElement;

/**
 * The limits for multipart requests (file uploads), for {@link Service#multipart(MultipartOptions)}:
 * <pre>{@code
 * multipart(MultipartOptions.create().maxFileSize(10_000_000).maxRequestSize(20_000_000));
 * }</pre>
 * The options become the {@link MultipartConfigElement} of Jakarta Servlet.
 */
public final class MultipartOptions {

    /**
     * The default for the size of one file: 10 MiB.
     */
    public static final long DEFAULT_MAX_FILE_SIZE = 10L * 1024 * 1024;

    /**
     * The default for the size of a request: 20 MiB.
     */
    public static final long DEFAULT_MAX_REQUEST_SIZE = 20L * 1024 * 1024;

    private String location = System.getProperty("java.io.tmpdir");
    private long maxFileSize = DEFAULT_MAX_FILE_SIZE;
    private long maxRequestSize = DEFAULT_MAX_REQUEST_SIZE;
    private int fileSizeThreshold = 0;

    private MultipartOptions() {
    }

    /**
     * @return options with the default limits: files of up to 10 MiB, requests of up to 20 MiB, and the temporary
     * directory of the JVM ({@code java.io.tmpdir}) for the files
     */
    public static MultipartOptions create() {
        return new MultipartOptions();
    }

    /**
     * @param directory the directory uploaded files are stored in while the request is handled
     * @return these options
     */
    public MultipartOptions location(Path directory) {
        if (directory == null) {
            throw new IllegalArgumentException("The directory for uploaded files must not be null");
        }
        this.location = directory.toString();
        return this;
    }

    /**
     * @param bytes the largest size of one uploaded file, -1 for no limit
     * @return these options
     */
    public MultipartOptions maxFileSize(long bytes) {
        this.maxFileSize = limit(bytes);
        return this;
    }

    /**
     * @param bytes the largest size of a multipart request, all its files and fields together; -1 for no limit
     * @return these options
     */
    public MultipartOptions maxRequestSize(long bytes) {
        this.maxRequestSize = limit(bytes);
        return this;
    }

    /**
     * @param bytes the size from which a part is written to the directory instead of being kept in memory. The
     *              default is 0: every file is written to the directory.
     * @return these options
     */
    public MultipartOptions fileSizeThreshold(int bytes) {
        if (bytes < 0) {
            throw new IllegalArgumentException("The file size threshold must not be negative");
        }
        this.fileSizeThreshold = bytes;
        return this;
    }

    /**
     * @return the options as the multipart configuration of Jakarta Servlet
     */
    public MultipartConfigElement toMultipartConfigElement() {
        return new MultipartConfigElement(location, maxFileSize, maxRequestSize, fileSizeThreshold);
    }

    private static long limit(long bytes) {
        if (bytes < -1) {
            throw new IllegalArgumentException("A size limit is a number of bytes, or -1 for no limit");
        }
        return bytes;
    }
}
