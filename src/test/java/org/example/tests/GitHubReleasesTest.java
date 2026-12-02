package org.example.tests;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;

import org.example.launcher.GitHubReleases;
import org.junit.jupiter.api.Test;

class GitHubReleasesTest {
    private static final String SHA = "a".repeat(64);

    private static String gameAsset(String version) {
        String name = "hero-of-the-draws+" + version + ".jar";
        return asset(name, "https://github.com/o/r/releases/download/v" + version + "/" + name, null);
    }

    private static String asset(String name, String url, String digest) {
        return """
                {"name": "%s", "size": 1234, "browser_download_url": "%s"%s}"""
                .formatted(name, url, digest == null ? "" : ", \"digest\": \"" + digest + "\"");
    }

    private static String release(String tag, boolean prerelease, boolean draft, String... assets) {
        return """
                {"tag_name": "%s", "prerelease": %s, "draft": %s, "assets": [%s]}"""
                .formatted(tag, prerelease, draft, String.join(",", assets));
    }

    private static String release(String version, String... assets) {
        return release("v" + version, version.contains("-"), false, assets);
    }

    private static final String LAUNCHER_RELEASE = release("launcher", true, false,
            asset("launcher.jar", "https://github.com/o/r/releases/download/launcher/launcher.jar", null));

    private static String releases(String... releases) {
        return "[" + String.join(",", releases) + "]";
    }

    private static GitHubReleases.Release newest(String... releases) throws IOException {
        return GitHubReleases.parseNewestRelease(releases(releases));
    }

    @Test
    void installsPreReleasesWhenThatIsAllThereIs() throws IOException {
        // The real situation: only a beta and the launcher release exist, both marked pre-release.
        var release = newest(LAUNCHER_RELEASE, release("0.1.0-beta", gameAsset("0.1.0-beta")));

        assertEquals("v0.1.0-beta", release.tag());
        assertEquals("hero-of-the-draws+0.1.0-beta.jar", release.asset().name());
    }

    @Test
    void picksHighestVersionNotNewestDate() throws IOException {
        // GitHub lists newest first; a 0.1.1 hotfix published after 0.2.0 must not win.
        var release = newest(
                release("0.1.1", gameAsset("0.1.1")),
                release("0.2.0", gameAsset("0.2.0")),
                release("0.2.0-beta", gameAsset("0.2.0-beta")),
                LAUNCHER_RELEASE);

        assertEquals("v0.2.0", release.tag());
    }

    @Test
    void normalReleaseBeatsItsOwnPreRelease() throws IOException {
        assertEquals("v1.0.0", newest(
                release("1.0.0-rc.1", gameAsset("1.0.0-rc.1")),
                release("1.0.0", gameAsset("1.0.0"))).tag());
    }

    @Test
    void ignoresDraftsAndReleasesWithoutGameJar() throws IOException {
        var release = newest(
                release("v9.0.0", false, true, gameAsset("9.0.0")),
                release("5.0.0"),
                release("1.0.0", gameAsset("1.0.0")));

        assertEquals("v1.0.0", release.tag());
    }

    @Test
    void readsChecksumAndAcceptsRenamedPlus() throws IOException {
        String renamed = "hero-of-the-draws.1.2.0.jar";
        var release = newest(release("1.2.0",
                asset(renamed, "https://github.com/o/r/releases/download/v1.2.0/" + renamed, "sha256:" + SHA)));

        assertEquals(renamed, release.asset().name());
        assertEquals(SHA, release.asset().sha256());
        assertEquals(1234, release.asset().size());
    }

    @Test
    void failsWhenNothingIsPublished() {
        assertThrows(IOException.class, () -> newest());
        assertThrows(IOException.class, () -> newest(LAUNCHER_RELEASE));
    }

    @Test
    void failsWhenNewestReleaseHasTwoGameJars() {
        assertThrows(IOException.class, () -> newest(
                release("1.0.0", gameAsset("1.0.0")),
                release("1.1.0", gameAsset("1.1.0"), gameAsset("1.0.9"))));
    }

    @Test
    void refusesDownloadsFromOtherHostsOrPlainHttp() {
        String name = "hero-of-the-draws+1.0.0.jar";
        assertThrows(IOException.class, () -> newest(release("1.0.0",
                asset(name, "https://evil.example.com/" + name, null))));
        assertThrows(IOException.class, () -> newest(release("1.0.0",
                asset(name, "http://github.com/o/r/releases/download/v1.0.0/" + name, null))));
    }

    @Test
    void rejectsMalformedChecksumAndGarbage() {
        String name = "hero-of-the-draws+1.0.0.jar";
        assertThrows(IOException.class, () -> newest(release("1.0.0",
                asset(name, "https://github.com/o/r/releases/download/v1.0.0/" + name, "md5:abc"))));
        assertThrows(IOException.class, () -> GitHubReleases.parseNewestRelease("<html>"));
        assertThrows(IOException.class, () -> GitHubReleases.parseNewestRelease("{\"message\": \"Not Found\"}"));
    }
}
