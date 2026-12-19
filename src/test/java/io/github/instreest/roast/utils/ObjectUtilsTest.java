/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.utils;

import org.junit.Test;

import static org.junit.Assert.*;

public class ObjectUtilsTest {

    @Test
    public void testIsEmpty_whenArrayIsEmpty() throws Exception {

        assertTrue("Should return false because array is empty", ObjectUtils.isEmpty(new Object[]{}));

    }

    @Test
    public void testIsEmpty_whenArrayIsNotEmpty() throws Exception {

        assertFalse("Should return false because array is not empty", ObjectUtils.isEmpty(new Integer[]{1,2}));

    }
}