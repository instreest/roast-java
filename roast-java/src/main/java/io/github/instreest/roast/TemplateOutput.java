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

import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Collects a rendered page as UTF-8, the way it is sent. In contrast to a String the page does not have to be encoded
 * and copied as a whole afterwards.
 * <p>
 * The page is kept until it is complete. An exception while it is rendered can therefore still be answered with an error
 * page, and filters can still change the response. Not to be used by several threads at the same time.
 */
public final class TemplateOutput extends Writer {

    private static final int FIRST_BLOCK = 8 * 1024;
    private static final int LARGEST_BLOCK = 64 * 1024;

    private final List<byte[]> fullBlocks = new ArrayList<>();
    private byte[] block = new byte[FIRST_BLOCK];
    private int position;
    /** The first half of a character that is written in two parts, 0 if there is none. */
    private char highSurrogate;

    TemplateOutput() {
        // created by BufferedTemplateEngine
    }

    @Override
    public void write(int c) {
        encode((char) c);
    }

    @Override
    public void write(char[] text, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, text.length);
        int from = offset;
        int end = offset + length;
        while (from < end) {
            if (highSurrogate == 0) {
                ensureSpace();
                // Nearly all of a page is ASCII, which is the same in UTF-8
                int n = Math.min(end - from, block.length - position);
                int i = 0;
                for (; i < n; i++) {
                    char c = text[from + i];
                    if (c >= 0x80) {
                        break;
                    }
                    block[position + i] = (byte) c;
                }
                position += i;
                from += i;
                if (i == n) {
                    continue;
                }
            }
            encode(text[from++]);
        }
    }

    @Override
    public void write(String text, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, text.length());
        // Not shared with the method for arrays: a copy of the text or a call per character would cost more than it
        int from = offset;
        int end = offset + length;
        while (from < end) {
            if (highSurrogate == 0) {
                ensureSpace();
                int n = Math.min(end - from, block.length - position);
                int i = 0;
                for (; i < n; i++) {
                    char c = text.charAt(from + i);
                    if (c >= 0x80) {
                        break;
                    }
                    block[position + i] = (byte) c;
                }
                position += i;
                from += i;
                if (i == n) {
                    continue;
                }
            }
            encode(text.charAt(from++));
        }
    }

    @Override
    public void write(String text) {
        write(text, 0, text.length());
    }

    /**
     * Writes text that is already encoded, such as the static parts of a compiled template.
     *
     * @param utf8 the text in UTF-8
     */
    public void writeUtf8(byte[] utf8) {
        endCharacter();
        int from = 0;
        while (from < utf8.length) {
            ensureSpace();
            int n = Math.min(utf8.length - from, block.length - position);
            System.arraycopy(utf8, from, block, position, n);
            position += n;
            from += n;
        }
    }

    /**
     * Does nothing, the page is sent when it is complete.
     */
    @Override
    public void flush() {
        // see above
    }

    /**
     * Does nothing.
     */
    @Override
    public void close() {
        // nothing to release
    }

    /**
     * @return true if nothing has been written
     */
    public boolean isEmpty() {
        return fullBlocks.isEmpty() && position == 0 && highSurrogate == 0;
    }

    /**
     * Sends the page.
     *
     * @param out where to write the page in UTF-8
     * @throws IOException if it can not be written
     */
    public void writeTo(OutputStream out) throws IOException {
        endCharacter();
        for (byte[] full : fullBlocks) {
            out.write(full);
        }
        out.write(block, 0, position);
    }

    /**
     * @return the page
     */
    @Override
    public String toString() {
        endCharacter();
        int size = position;
        for (byte[] full : fullBlocks) {
            size += full.length;
        }
        byte[] page = new byte[size];
        int at = 0;
        for (byte[] full : fullBlocks) {
            System.arraycopy(full, 0, page, at, full.length);
            at += full.length;
        }
        System.arraycopy(block, 0, page, at, position);
        return new String(page, StandardCharsets.UTF_8);
    }

    private void encode(char c) {
        if (highSurrogate != 0 && Character.isLowSurrogate(c)) {
            int codePoint = Character.toCodePoint(highSurrogate, c);
            highSurrogate = 0;
            put(0xF0 | codePoint >> 18);
            put(0x80 | codePoint >> 12 & 0x3F);
            put(0x80 | codePoint >> 6 & 0x3F);
            put(0x80 | codePoint & 0x3F);
            return;
        }
        endCharacter();
        if (c < 0x80) {
            put(c);
        } else if (c < 0x800) {
            put(0xC0 | c >> 6);
            put(0x80 | c & 0x3F);
        } else if (Character.isHighSurrogate(c)) {
            highSurrogate = c;
        } else if (Character.isLowSurrogate(c)) {
            put('?');
        } else {
            put(0xE0 | c >> 12);
            put(0x80 | c >> 6 & 0x3F);
            put(0x80 | c & 0x3F);
        }
    }

    /** Replaces half a character that the other half did not follow, like String.getBytes. */
    private void endCharacter() {
        if (highSurrogate != 0) {
            highSurrogate = 0;
            put('?');
        }
    }

    private void put(int b) {
        ensureSpace();
        block[position++] = (byte) b;
    }

    private void ensureSpace() {
        if (position == block.length) {
            fullBlocks.add(block);
            block = new byte[Math.min(block.length * 2, LARGEST_BLOCK)];
            position = 0;
        }
    }
}
