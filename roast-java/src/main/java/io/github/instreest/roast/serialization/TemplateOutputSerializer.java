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
package io.github.instreest.roast.serialization;

import java.io.IOException;
import java.io.OutputStream;

import io.github.instreest.roast.TemplateOutput;

/**
 * Serializer for rendered templates, which are already encoded.
 */
class TemplateOutputSerializer extends Serializer {

    @Override
    public boolean canProcess(Object element) {
        return element instanceof TemplateOutput;
    }

    @Override
    public void process(OutputStream outputStream, Object element) throws IOException {
        ((TemplateOutput) element).writeTo(outputStream);
    }

}
