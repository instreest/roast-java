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
package io.github.instreest.roast.debug;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the source of a line of a stack trace in the project that is being debugged.
 */
final class SourceFinder {

    private static final List<String> SOURCE_DIRECTORIES =
        List.of("src/main/java", "src/main/kotlin", "src/test/java", "src/test/kotlin", "src", "");
    /** target/classes, bin/main, out/production/name and build/classes/java/main are up to this deep in a project. */
    private static final int MAX_DEPTH = 4;
    private static final int LINES_AROUND = 6;

    /**
     * Lines of a source file.
     *
     * @param file      the file
     * @param firstLine the number of the first of the lines
     * @param lines     the lines
     */
    record Snippet(Path file, int firstLine, List<String> lines) {
    }

    /**
     * @return the source around the line, null if the source is not found, as for the classes of libraries
     */
    Snippet find(StackTraceElement element) {
        if (element.getFileName() == null || element.getLineNumber() < 1) {
            return null;
        }
        String className = element.getClassName();
        String directory = className.substring(0, className.lastIndexOf('.') + 1).replace('.', '/');
        try {
            Path classes = codeLocation(className);
            if (classes == null) {
                return null;
            }
            if (!Files.isDirectory(classes)) {
                // "java HelloWorld.java" runs the source file itself; anything else is the jar of a library
                return classes.endsWith(element.getFileName()) ? read(classes, element.getLineNumber()) : null;
            }
            for (Path project : projectDirectories(classes)) {
                for (String sources : SOURCE_DIRECTORIES) {
                    Path file = project.resolve(sources).resolve(directory + element.getFileName());
                    if (Files.isRegularFile(file)) {
                        return read(file, element.getLineNumber());
                    }
                }
            }
        } catch (IOException | InvalidPathException | SecurityException e) {
            // The page is shown without the source
        }
        return null;
    }

    private static Snippet read(Path file, int line) throws IOException {
        // Decoding this way replaces what is not UTF-8 instead of failing
        List<String> lines = new String(Files.readAllBytes(file), StandardCharsets.UTF_8).lines().toList();
        if (line > lines.size()) {
            return null; // changed since it was compiled
        }
        int first = Math.max(1, line - LINES_AROUND);
        int last = Math.min(lines.size(), line + LINES_AROUND);
        return new Snippet(file.toAbsolutePath().normalize(), first, lines.subList(first - 1, last));
    }

    /**
     * The directories above the one with the classes, one of which is the project.
     */
    private static List<Path> projectDirectories(Path classes) {
        List<Path> directories = new ArrayList<>();
        Path directory = classes.getParent();
        for (int depth = 0; directory != null && depth < MAX_DEPTH; depth++) {
            directories.add(directory);
            directory = directory.getParent();
        }
        return directories;
    }

    /**
     * What the class was loaded from: a directory, a jar or a source file. Null if it is not known.
     */
    private static Path codeLocation(String className) {
        try {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            Class<?> type = Class.forName(className, false, loader != null ? loader : SourceFinder.class.getClassLoader());
            CodeSource codeSource = type.getProtectionDomain().getCodeSource();
            URL location = codeSource == null ? null : codeSource.getLocation();
            if (location == null || !"file".equals(location.getProtocol())) {
                return null;
            }
            return Path.of(new URI(location.toString())).toAbsolutePath();
        } catch (ClassNotFoundException | LinkageError | URISyntaxException | IllegalArgumentException e) {
            return null;
        }
    }
}
