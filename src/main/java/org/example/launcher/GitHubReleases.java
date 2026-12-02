package org.example.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.regex.Pattern;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Finds and downloads the game jar from the newest GitHub release.
 *
 * <p>"Newest" means the highest semantic version among the repository's game
 * releases (tags like {@code v1.2.0} or {@code v0.1.0-beta} with a game jar
 * attached), pre-releases included. Drafts and other releases (such as the
 * {@code launcher} release) are ignored.
 *
 * <p>Talks only to {@code api.github.com} (release info) and {@code github.com}
 * (the download, which GitHub redirects to its own file servers). Sends no
 * personal information and no credentials; the repository must be public.
 */
public final class GitHubReleases {
    /** Repository whose releases contain the game. */
    public static final String REPOSITORY = "kennerhartman/cse199r-game";

    /**
     * Release files that are the game, e.g. {@code hero-of-the-draws+1.2.0.jar}
     * (built by {@code ./gradlew shadowJar}). GitHub may replace
     * the '+' when the file is uploaded, so a '.' is accepted too.
     */
    static final Pattern GAME_ASSET_PATTERN = Pattern.compile("hero-of-the-draws[+.][0-9A-Za-z.+-]+\\.jar");

    /** Refuse anything implausibly large before downloading it. */
    static final long MAX_DOWNLOAD_BYTES = 1024L * 1024 * 1024;

    private static final String USER_AGENT = "HeroOfTheDraw-Launcher";
    /** Newest 100 releases; far more than this project will have between game versions. */
    private static final URI RELEASES_URI =
            URI.create("https://api.github.com/repos/" + REPOSITORY + "/releases?per_page=100");

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL) // never follows https -> http
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public record Release(String tag, Asset asset) {
    }

    /** @param sha256 checksum GitHub publishes for the file, or null if it has none. */
    public record Asset(String name, long size, URI downloadUrl, @Nullable String sha256) {
    }

    /** Asks GitHub for the newest game release (highest version, pre-releases included). */
    public Release fetchLatest() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(RELEASES_URI)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", USER_AGENT)
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();

        HttpResponse<String> response = this.client.send(request, HttpResponse.BodyHandlers.ofString());

        return switch (response.statusCode()) {
            case 200 -> parseNewestRelease(response.body());
            case 404 -> throw new IOException("Could not find the game on GitHub (" + REPOSITORY + ").");
            case 403, 429 -> throw new IOException("GitHub is limiting requests right now. Please try again in a few minutes.");
            default -> throw new IOException("GitHub returned an error (HTTP " + response.statusCode() + ").");
        };
    }

    /**
     * Picks the newest game release from GitHub's list of releases.
     *
     * <p>Only the chosen release is checked strictly: if it is broken (bad link, two
     * game jars...) an error is reported rather than quietly installing an older version.
     */
    public static Release parseNewestRelease(String json) throws IOException {
        JsonArray releases;

        try {
            releases = JsonParser.parseString(json).getAsJsonArray();
        } catch (RuntimeException e) {
            throw new IOException("GitHub sent an unexpected response.", e);
        }

        JsonObject newest = null;
        SemanticVersion newestVersion = null;

        for (JsonElement element : releases) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject release = element.getAsJsonObject();
            JsonElement draft = release.get("draft");

            if (draft != null && draft.isJsonPrimitive() && draft.getAsBoolean()) {
                continue;
            }

            String tag = string(release, "tag_name");
            SemanticVersion version = tag == null || !tag.startsWith("v")
                    ? null
                    : SemanticVersion.parse(tag).orElse(null);

            if (version == null || !hasGameAsset(release)) {
                continue;
            }

            if (newestVersion == null || version.compareTo(newestVersion) > 0) {
                newest = release;
                newestVersion = version;
            }
        }

        if (newest == null) {
            throw new IOException("No version of the game has been published on GitHub yet.");
        }

        return parseRelease(newest);
    }

    private static boolean hasGameAsset(JsonObject release) {
        if (!release.has("assets") || !release.get("assets").isJsonArray()) {
            return false;
        }

        for (JsonElement element : release.getAsJsonArray("assets")) {
            if (element.isJsonObject()) {
                String name = string(element.getAsJsonObject(), "name");

                if (name != null && GAME_ASSET_PATTERN.matcher(name).matches()) {
                    return true;
                }
            }
        }

        return false;
    }

    /** Extracts the release tag and the game jar asset from one release in GitHub's JSON. */
    static Release parseRelease(JsonObject root) throws IOException {
        String tag = string(root, "tag_name");

        if (tag == null || tag.isBlank() || tag.length() > 100) {
            throw new IOException("GitHub sent a release without a valid version name.");
        }

        JsonArray assets = root.has("assets") && root.get("assets").isJsonArray()
                ? root.getAsJsonArray("assets")
                : new JsonArray();

        JsonObject asset = null;

        for (JsonElement element : assets) {
            if (!element.isJsonObject()) {
                continue;
            }

            String name = string(element.getAsJsonObject(), "name");

            if (name == null || !GAME_ASSET_PATTERN.matcher(name).matches()) {
                continue;
            }

            if (asset != null) {
                throw new IOException("Version " + tag + " on GitHub has more than one game file; not sure which to install.");
            }

            asset = element.getAsJsonObject();
        }

        if (asset == null) {
            throw new IOException("Version " + tag + " on GitHub does not include the game file.");
        }

        String url = string(asset, "browser_download_url");
        URI downloadUrl;

        try {
            downloadUrl = URI.create(url == null ? "" : url);
        } catch (IllegalArgumentException e) {
            throw new IOException("GitHub sent an invalid download link.", e);
        }

        if (!"https".equals(downloadUrl.getScheme()) || !"github.com".equalsIgnoreCase(downloadUrl.getHost())) {
            throw new IOException("Refusing to download from an unexpected location: " + downloadUrl);
        }

        long size = asset.has("size") ? asset.get("size").getAsLong() : -1;

        if (size <= 0 || size > MAX_DOWNLOAD_BYTES) {
            throw new IOException("The game file on GitHub has an invalid size.");
        }

        return new Release(tag, new Asset(string(asset, "name"), size, downloadUrl, parseDigest(string(asset, "digest"))));
    }

    /** GitHub publishes digests as {@code "sha256:<hex>"}. */
    private static @Nullable String parseDigest(@Nullable String digest) throws IOException {
        if (digest == null) {
            return null;
        }

        if (!digest.startsWith("sha256:") || !digest.substring(7).matches("[0-9a-fA-F]{64}")) {
            throw new IOException("GitHub sent an invalid checksum for the game file.");
        }

        return digest.substring(7).toLowerCase();
    }

    private static @Nullable String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    /**
     * Downloads {@code asset} into {@code target}, checking its size and, when
     * GitHub provides one, its SHA-256 checksum.
     *
     * @return true if the checksum was verified, false if GitHub didn't provide one (size still checked).
     * @throws IOException if the download fails or doesn't match; {@code target} may then hold partial data.
     */
    public boolean download(Asset asset, Path target, ProgressListener progress) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(asset.downloadUrl())
                .header("Accept", "application/octet-stream")
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();

        HttpResponse<InputStream> response = this.client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        MessageDigest digest = GameInstaller.newSha256();

        try (InputStream input = response.body()) {
            if (response.statusCode() != 200) {
                throw new IOException("Download failed (HTTP " + response.statusCode() + ").");
            }

            if (!"https".equals(response.uri().getScheme())) {
                throw new IOException("Refusing an insecure download.");
            }

            try (OutputStream output = Files.newOutputStream(target,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                byte[] buffer = new byte[64 * 1024];
                long total = 0;
                int read;

                while ((read = input.read(buffer)) != -1) {
                    total += read;

                    if (total > asset.size()) {
                        throw new IOException("The download is larger than GitHub said it would be.");
                    }

                    if (Thread.currentThread().isInterrupted()) {
                        throw new InterruptedIOException("Download cancelled.");
                    }

                    digest.update(buffer, 0, read);
                    output.write(buffer, 0, read);
                    progress.progress(total, asset.size());
                }

                if (total != asset.size()) {
                    throw new IOException("The download was incomplete. Please try again.");
                }
            }
        }

        if (asset.sha256() == null) {
            return false;
        }

        if (!asset.sha256().equals(HexFormat.of().formatHex(digest.digest()))) {
            throw new IOException("The downloaded file is damaged (checksum mismatch). Please try again.");
        }

        return true;
    }
}
