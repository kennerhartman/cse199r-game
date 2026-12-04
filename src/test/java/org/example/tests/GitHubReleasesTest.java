package org.example.tests;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;

import org.example.launcher.GitHubReleases;
import org.junit.jupiter.api.Test;

class GitHubReleasesTest {
    private static final String SHA = "a".repeat(64);
    private static final String GAME = "hero-of-the-draws+1.2.0.jar";
    private static final String GAME_URL = "https://github.com/o/r/releases/download/v1.2.0/" + GAME;

    private static String asset(String name, String url, String digest) {
        return """
                {"name": "%s", "size": 1234, "browser_download_url": "%s"%s}"""
                .formatted(name, url, digest == null ? "" : ", \"digest\": \"" + digest + "\"");
    }

    private static String release(String... assets) {
        return """
                {"tag_name": "v1.2.0", "assets": [
                  {"name": "launcher.jar", "size": 10,
                   "browser_download_url": "https://github.com/o/r/releases/download/launcher/launcher.jar"},
                  %s
                ]}""".formatted(String.join(",", assets));
    }

    @Test
    void picksTheVersionedGameJar() throws IOException {
        var release = GitHubReleases.parseLatestRelease(release(asset(GAME, GAME_URL, "sha256:" + SHA)));

        assertEquals("v1.2.0", release.tag());
        assertEquals(GAME, release.asset().name());
        assertEquals(1234, release.asset().size());
        assertEquals(SHA, release.asset().sha256());
    }

    @Test
    void acceptsNameWhereGitHubReplacedThePlus() throws IOException {
        String renamed = "hero-of-the-draws.1.2.0.jar";
        var release = GitHubReleases.parseLatestRelease(release(
                asset(renamed, "https://github.com/o/r/releases/download/v1.2.0/" + renamed, null)));

        assertEquals(renamed, release.asset().name());
    }

    @Test
    void checksumIsOptional() throws IOException {
        assertNull(GitHubReleases.parseLatestRelease(release(asset(GAME, GAME_URL, null))).asset().sha256());
    }

    @Test
    void failsWhenReleaseHasNoGameJar() {
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease(release(
                asset("Other.jar", "https://github.com/o/r/releases/download/v1.2.0/Other.jar", null))));
    }

    @Test
    void failsWhenReleaseHasTwoGameJars() {
        String other = "hero-of-the-draws+1.1.0.jar";
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease(release(
                asset(GAME, GAME_URL, null),
                asset(other, "https://github.com/o/r/releases/download/v1.2.0/" + other, null))));
    }

    @Test
    void refusesDownloadsFromOtherHostsOrPlainHttp() {
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease(release(
                asset(GAME, "https://evil.example.com/" + GAME, null))));
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease(release(
                asset(GAME, GAME_URL.replace("https://", "http://"), null))));
    }

    @Test
    void rejectsMalformedChecksumAndGarbage() {
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease(release(
                asset(GAME, GAME_URL, "md5:abc"))));
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease("<html>"));
    }

    private static String tagged(String tag, boolean draft, boolean prerelease) {
        return """
                {"tag_name": "%s", "draft": %s, "prerelease": %s, "assets": []}""".formatted(tag, draft, prerelease);
    }

    private static String tagOf(String json) {
        return com.google.gson.JsonParser.parseString(json).getAsJsonObject().get("tag_name").getAsString();
    }

    @Test
    void picksHighestVersionIncludingPreReleases() throws IOException {
        String list = "[" + String.join(",",
                tagged("launcher", false, true),
                tagged("v0.1.0-beta", false, true),
                tagged("v0.1.1-beta", false, true)) + "]";

        assertEquals("v0.1.1-beta", tagOf(GitHubReleases.pickHighestVersion(list)));
    }

    @Test
    void prefersFinalReleaseOverItsPreReleaseAndSkipsDrafts() throws IOException {
        String list = "[" + String.join(",",
                tagged("v2.0.0", true, false),
                tagged("v1.0.0-beta.2", false, true),
                tagged("v1.0.0", false, false)) + "]";

        assertEquals("v1.0.0", tagOf(GitHubReleases.pickHighestVersion(list)));
    }

    @Test
    void failsWhenNoVersionIsPublished() {
        assertThrows(IOException.class, () -> GitHubReleases.pickHighestVersion("[]"));
        assertThrows(IOException.class, () -> GitHubReleases.pickHighestVersion(
                "[" + tagged("launcher", false, true) + "]"));
        assertThrows(IOException.class, () -> GitHubReleases.pickHighestVersion("{}"));
    }
}
