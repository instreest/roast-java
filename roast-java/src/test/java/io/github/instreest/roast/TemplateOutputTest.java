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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TemplateOutputTest {

    /** 1 to 4 bytes in UTF-8, and halves of characters that belong to nothing */
    private static final String[] PARTS =
        {"a", "<b>", "\u007f\u0080", "\u07ff\u0800", "é", "日本語", "\uffff", "😀", "\ud83d", "\ude00"};

    @Test
    public void shouldEncodeLikeString() throws IOException {
        Random random = new Random(1);
        for (int run = 0; run < 200; run++) {
            StringBuilder expected = new StringBuilder();
            TemplateOutput output = new TemplateOutput();
            // Long enough to cross the borders of the blocks at varying characters
            for (int length = random.nextInt(60_000); expected.length() < length; ) {
                String part = PARTS[random.nextInt(PARTS.length)].repeat(1 + random.nextInt(300));
                switch (random.nextInt(4)) {
                    case 0 -> output.write(part);
                    case 1 -> output.write(("x" + part + "x").toCharArray(), 1, part.length());
                    case 2 -> output.write("x" + part + "x", 1, part.length());
                    default -> part.chars().forEach(output::write);
                }
                expected.append(part);
            }
            assertArrayEquals(expected.toString().getBytes(StandardCharsets.UTF_8), bytes(output));
        }
    }

    @Test
    public void characterInTwoParts_shouldBeOneCharacter() throws IOException {
        TemplateOutput output = new TemplateOutput();
        output.write("a\ud83d");
        output.write("\ude00b");
        assertEquals("a😀b", output.toString());
        assertArrayEquals("a😀b".getBytes(StandardCharsets.UTF_8), bytes(output));
    }

    @Test
    public void writeUtf8_shouldKeepTheOrder() {
        TemplateOutput output = new TemplateOutput();
        output.write("1");
        output.writeUtf8("é".repeat(100_000).getBytes(StandardCharsets.UTF_8));
        output.write("2");
        assertEquals("1" + "é".repeat(100_000) + "2", output.toString());
    }

    @Test
    public void isEmpty() {
        TemplateOutput output = new TemplateOutput();
        assertTrue(output.isEmpty());
        assertEquals("", output.toString());
        output.write("");
        assertTrue(output.isEmpty());
        output.write('a');
        assertFalse(output.isEmpty());
    }

    private static byte[] bytes(TemplateOutput output) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        output.writeTo(out);
        return out.toByteArray();
    }
}
