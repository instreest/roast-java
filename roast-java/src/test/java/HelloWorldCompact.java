/*
 * This file was added by the roast-java fork of Spark (https://github.com/perwendel/spark) in 2026.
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
import static io.github.instreest.roast.Roast.*;

// Hello World as a compact source file (JEP 512): no class declaration, an instance main method.
// A compact source file has no package, which is why this example is not in io.github.instreest.roast.examples.hello.
void main() {
    get("/hello", (request, response) -> "Hello World!");
}
