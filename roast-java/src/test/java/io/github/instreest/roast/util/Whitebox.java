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
package io.github.instreest.roast.util;

import java.lang.reflect.Field;

/**
 * Minimal reflection helper for tests, replacing PowerMock's Whitebox (PowerMock does not run on current JDKs).
 */
public final class Whitebox {

    private Whitebox() {
    }

    @SuppressWarnings("unchecked")
    public static <T> T getInternalState(Object target, String fieldName) {
        try {
            return (T) field(target, fieldName).get(instance(target));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void setInternalState(Object target, String fieldName, Object value) {
        try {
            field(target, fieldName).set(instance(target), value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object instance(Object target) {
        return target instanceof Class ? null : target;
    }

    private static Field field(Object target, String fieldName) {
        Class<?> type = target instanceof Class ? (Class<?>) target : target.getClass();
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) {
                // look in the super class
            }
        }
        throw new IllegalArgumentException("No field '" + fieldName + "' in " + type);
    }
}
