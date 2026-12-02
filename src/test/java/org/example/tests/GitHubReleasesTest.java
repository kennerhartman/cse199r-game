package org.example.tests;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;

import org.example.launcher.GitHubReleases;
import org.junit.jupiter.api.Test;

class GitHubReleasesTest {
    private static final String SHA = "a".repeat(64);

    private static String release(String assetName, String url, String digest) {
        return """
                {"tag_name": "v1.2.0", "assets": [
                  {"name": "HeroOfTheDraw-Launcher.jar", "size": 10,
                   "browser_download_url": "https://github.com/o/r/releases/download/v1.2.0/HeroOfTheDraw-Launcher.jar"},
                  {"name": "%s", "size": 1234, "browser_download_url": "%s"%s}
                ]}""".formatted(assetName, url, digest == null ? "" : ", \"digest\": \"" + digest + "\"");
    }

    @Test
    void picksTheGameJarAsset() throws IOException {
        var release = GitHubReleases.parseLatestRelease(release("HeroOfTheDraw.jar",
                "https://github.com/o/r/releases/download/v1.2.0/HeroOfTheDraw.jar", "sha256:" + SHA));

        assertEquals("v1.2.0", release.tag());
        assertEquals("HeroOfTheDraw.jar", release.asset().name());
        assertEquals(1234, release.asset().size());
        assertEquals(SHA, release.asset().sha256());
    }

    @Test
    void checksumIsOptional() throws IOException {
        var release = GitHubReleases.parseLatestRelease(release("HeroOfTheDraw.jar",
                "https://github.com/o/r/releases/download/v1.2.0/HeroOfTheDraw.jar", null));

        assertNull(release.asset().sha256());
    }

    @Test
    void failsWhenReleaseHasNoGameJar() {
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease(release("Other.jar",
                "https://github.com/o/r/releases/download/v1.2.0/Other.jar", null)));
    }

    @Test
    void refusesDownloadsFromOtherHostsOrPlainHttp() {
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease(release("HeroOfTheDraw.jar",
                "https://evil.example.com/HeroOfTheDraw.jar", null)));
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease(release("HeroOfTheDraw.jar",
                "http://github.com/o/r/releases/download/v1.2.0/HeroOfTheDraw.jar", null)));
    }

    @Test
    void rejectsMalformedChecksumAndGarbage() {
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease(release("HeroOfTheDraw.jar",
                "https://github.com/o/r/releases/download/v1.2.0/HeroOfTheDraw.jar", "md5:abc")));
        assertThrows(IOException.class, () -> GitHubReleases.parseLatestRelease("<html>"));
    }
}
