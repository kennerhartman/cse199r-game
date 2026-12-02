package org.example.launcher;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A semantic version (https://semver.org) such as {@code 1.2.0} or
 * {@code 1.3.0-beta.1}, ordered by semver precedence:
 * {@code 1.0.0-alpha < 1.0.0-alpha.1 < 1.0.0-beta < 1.0.0-beta.2 < 1.0.0-beta.11 < 1.0.0-rc.1 < 1.0.0}.
 * Build metadata ({@code +...}) is ignored when comparing.
 */
public record SemanticVersion(long major, long minor, long patch, List<String> preRelease)
        implements Comparable<SemanticVersion> {

    private static final Pattern SEMVER = Pattern.compile(
            "(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)"
                    + "(?:-((?:0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*)(?:\\.(?:0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*))*))?"
                    + "(?:\\+[0-9a-zA-Z-]+(?:\\.[0-9a-zA-Z-]+)*)?");

    public SemanticVersion {
        preRelease = List.copyOf(preRelease);
    }

    /** Parses {@code 1.2.0}, also accepting a leading {@code v} as used in release tags ({@code v1.2.0}). */
    public static Optional<SemanticVersion> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }

        String version = text.startsWith("v") ? text.substring(1) : text;
        Matcher matcher = SEMVER.matcher(version);

        if (!matcher.matches()) {
            return Optional.empty();
        }

        try {
            return Optional.of(new SemanticVersion(
                    Long.parseLong(matcher.group(1)),
                    Long.parseLong(matcher.group(2)),
                    Long.parseLong(matcher.group(3)),
                    matcher.group(4) == null ? List.of() : List.of(matcher.group(4).split("\\."))
            ));
        } catch (NumberFormatException e) {
            return Optional.empty(); // number too large
        }
    }

    public boolean isPreRelease() {
        return !this.preRelease.isEmpty();
    }

    @Override
    public int compareTo(SemanticVersion other) {
        int result = Long.compare(this.major, other.major);

        if (result == 0) {
            result = Long.compare(this.minor, other.minor);
        }

        if (result == 0) {
            result = Long.compare(this.patch, other.patch);
        }

        if (result != 0) {
            return result;
        }

        // A normal version is newer than any pre-release of it.
        if (this.preRelease.isEmpty() || other.preRelease.isEmpty()) {
            return Boolean.compare(this.preRelease.isEmpty(), other.preRelease.isEmpty());
        }

        for (int i = 0; i < Math.min(this.preRelease.size(), other.preRelease.size()); i++) {
            result = compareIdentifier(this.preRelease.get(i), other.preRelease.get(i));

            if (result != 0) {
                return result;
            }
        }

        return Integer.compare(this.preRelease.size(), other.preRelease.size());
    }

    /** Numeric identifiers compare as numbers and sort before alphanumeric ones. */
    private static int compareIdentifier(String a, String b) {
        boolean aNumeric = a.chars().allMatch(Character::isDigit);
        boolean bNumeric = b.chars().allMatch(Character::isDigit);

        if (aNumeric && bNumeric) {
            int byLength = Integer.compare(a.length(), b.length()); // no leading zeros, so longer = bigger
            return byLength != 0 ? byLength : a.compareTo(b);
        }

        if (aNumeric != bNumeric) {
            return aNumeric ? -1 : 1;
        }

        return a.compareTo(b);
    }

    @Override
    public String toString() {
        return this.major + "." + this.minor + "." + this.patch
                + (this.preRelease.isEmpty() ? "" : "-" + String.join(".", this.preRelease));
    }
}
