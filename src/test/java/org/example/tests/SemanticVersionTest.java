package org.example.tests;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.example.launcher.SemanticVersion;
import org.junit.jupiter.api.Test;

class SemanticVersionTest {
    private static SemanticVersion v(String text) {
        return SemanticVersion.parse(text).orElseThrow(() -> new AssertionError("not semver: " + text));
    }

    @Test
    void followsSemverPrecedence() {
        // Example ordering straight from https://semver.org (rule 11), plus a few more.
        List<String> ascending = List.of(
                "0.1.0-beta", "0.1.0", "0.2.0-alpha",
                "1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-alpha.beta", "1.0.0-beta",
                "1.0.0-beta.2", "1.0.0-beta.11", "1.0.0-rc.1", "1.0.0",
                "1.0.1", "1.2.0", "1.10.0", "2.0.0");

        for (int i = 0; i + 1 < ascending.size(); i++) {
            String lower = ascending.get(i);
            String higher = ascending.get(i + 1);
            assertTrue(v(lower).compareTo(v(higher)) < 0, lower + " should be lower than " + higher);
            assertTrue(v(higher).compareTo(v(lower)) > 0, higher + " should be higher than " + lower);
        }
    }

    @Test
    void ignoresBuildMetadataAndTagPrefix() {
        assertEquals(0, v("v1.2.0").compareTo(v("1.2.0+build.5")));
    }

    @Test
    void detectsPreReleases() {
        assertTrue(v("0.1.0-beta").isPreRelease());
        assertFalse(v("0.1.0+build").isPreRelease());
    }

    @Test
    void rejectsInvalidVersions() {
        for (String bad : List.of("1.2", "01.2.0", "1.2.0-", "launcher", "", "1.2.0-beta..1", "vv1.2.0")) {
            assertTrue(SemanticVersion.parse(bad).isEmpty(), bad);
        }
    }
}
