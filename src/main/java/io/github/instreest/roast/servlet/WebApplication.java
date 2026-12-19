/*
 * Copyright 2011- Per Wendel
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *  
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast",
 * and rename of the class from "SparkApplication" to "WebApplication".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.servlet;

/**
 * The application entry point when Roast is run in a servlet context.
 *
 * @author Per Wendel
 */
public interface WebApplication {

    /**
     * Invoked from the ApplicationFilter. Add routes here.
     */
    void init();

    /**
     * Invoked from the ApplicationFilter.
     */
    default void destroy() {}
}
