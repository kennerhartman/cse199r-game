package org.example.core.resource;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Optional;

/**
 * Resolves a directory that is bundled on the classpath (e.g. {@code "data"}) to
 * a {@link Path}, both when running from the IDE (plain folders) and from the
 * game jar (a zip file system).
 */
public final class ClasspathResources {
    private ClasspathResources() {
    }

    /**
     * @param directory a top-level classpath directory such as {@code "assets"}.
     * @return the directory as a walkable path, or empty if it is not bundled.
     */
    public static Optional<Path> root(String directory) throws IOException {
        URL url = ClasspathResources.class.getClassLoader().getResource(directory);

        if (url == null) {
            return Optional.empty();
        }

        try {
            URI uri = url.toURI();

            if ("jar".equals(uri.getScheme())) {
                return Optional.of(jarFileSystem(uri).getPath("/" + directory));
            }

            return Optional.of(Path.of(uri));
        } catch (URISyntaxException e) {
            throw new IOException("Invalid resource location: " + url, e);
        }
    }

    /**
     * Opening the same jar twice with {@code newFileSystem} throws, so reuse the
     * file system if an earlier call already opened it.
     */
    private static synchronized FileSystem jarFileSystem(URI uri) throws IOException {
        try {
            return FileSystems.getFileSystem(uri);
        } catch (FileSystemNotFoundException e) {
            return FileSystems.newFileSystem(uri, Collections.emptyMap());
        }
    }
}
