/*
 * NOTICE OF MODIFICATION:
 * This file has been modified from the original Spark source (https://github.com/perwendel/spark)
 * by the roast-java fork in 2026: move from the package "spark" to "io.github.instreest.roast",
 * and rename of the class from "SparkUtilsTest" to "RouteUtilsTest".
 * The original copyright and license notices are retained.
 */
package io.github.instreest.roast.utils;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.hamcrest.CoreMatchers.is;
import static org.junit.Assert.*;

public class RouteUtilsTest {

    @Test
    public void testConvertRouteToList() throws Exception {

        List<String> expected = Arrays.asList("api", "person", ":id");

        List<String> actual = RouteUtils.convertRouteToList("/api/person/:id");

        assertThat("Should return route as a list of individual elements that path is made of",
                actual,
                is(expected));

    }

    @Test
    public void testIsParam_whenParameterFormattedAsParm() throws Exception {

        assertTrue("Should return true because parameter follows convention of a parameter (:paramname)",
                RouteUtils.isParam(":param"));

    }

    @Test
    public void testIsParam_whenParameterNotFormattedAsParm() throws Exception {

        assertFalse("Should return false because parameter does not follows convention of a parameter (:paramname)",
                RouteUtils.isParam(".param"));

    }


    @Test
    public void testIsSplat_whenParameterIsASplat() throws Exception {

        assertTrue("Should return true because parameter is a splat (*)", RouteUtils.isSplat("*"));

    }

    @Test
    public void testIsSplat_whenParameterIsNotASplat() throws Exception {

        assertFalse("Should return true because parameter is not a splat (*)", RouteUtils.isSplat("!"));

    }

    @Test
    public void testRemoveDotSegments_leavesAPathWithoutThemAlone() {
        assertEquals("/", RouteUtils.removeDotSegments("/"));
        assertEquals("/api/person/1", RouteUtils.removeDotSegments("/api/person/1"));
        assertEquals("/api/person/", RouteUtils.removeDotSegments("/api/person/"));
        assertEquals("/files/a.b/.hidden/c..d", RouteUtils.removeDotSegments("/files/a.b/.hidden/c..d"));
        assertEquals("/caf%C3%A9/a%2Eb;v=1", RouteUtils.removeDotSegments("/caf%C3%A9/a%2Eb;v=1"));
    }

    @Test
    public void testRemoveDotSegments() {
        assertEquals("/admin", RouteUtils.removeDotSegments("/./admin"));
        assertEquals("/admin", RouteUtils.removeDotSegments("/x/../admin"));
        assertEquals("/protected/secret", RouteUtils.removeDotSegments("/protected/x/y/../../secret"));
        assertEquals("/files/private/doc", RouteUtils.removeDotSegments("/files/x/../private/./doc"));
    }

    @Test
    public void testRemoveDotSegments_keepsTheTrailingSlash() {
        assertEquals("/admin/", RouteUtils.removeDotSegments("/admin/."));
        assertEquals("/admin/", RouteUtils.removeDotSegments("/admin/x/.."));
        assertEquals("/admin/", RouteUtils.removeDotSegments("/admin/./"));
    }

    @Test
    public void testRemoveDotSegments_thatAreEncodedOrCarryAPathParameter() {
        assertEquals("/admin", RouteUtils.removeDotSegments("/%2e/admin"));
        assertEquals("/admin", RouteUtils.removeDotSegments("/x/%2E%2e/admin"));
        assertEquals("/admin", RouteUtils.removeDotSegments("/x/..;v=1/admin"));
        assertEquals("/admin", RouteUtils.removeDotSegments("/.;v=1/admin"));
    }

    @Test
    public void testRemoveDotSegments_keepsTheOtherSegmentsAsTheyWereSent() {
        assertEquals("/caf%C3%A9;v=1/a%2Fb", RouteUtils.removeDotSegments("/x/../caf%C3%A9;v=1/a%2Fb"));
        assertEquals("/a/%zz", RouteUtils.removeDotSegments("/a/./%zz"));
    }

    @Test
    public void testRemoveDotSegments_doesNotLeaveTheRoot() {
        assertEquals("/admin", RouteUtils.removeDotSegments("/../admin"));
        assertEquals("/", RouteUtils.removeDotSegments("/.."));
        assertEquals("/", RouteUtils.removeDotSegments("/x/../.."));
    }

    @Test
    public void testRemoveDotSegments_ofSomethingThatIsNotAnAbsolutePath() {
        assertEquals("*", RouteUtils.removeDotSegments("*"));
        assertEquals("", RouteUtils.removeDotSegments(""));
    }

}