package org.example.core.registry.loader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.example.core.registry.DataRegistry;
import org.example.core.resource.GameResources;
import org.example.core.serializer.JsonOps;
import org.example.util.Identifier;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

public class JsonDataLoader {
    private static final Gson GSON = new Gson();

    public <T> void populate(Identifier name, DataRegistry<T> registry) {
        String namespace = name.namespace;
        String directory = "data/" + namespace + "/" + name.path;

        Map<String, Path> files;

        try {
            files = GameResources.list(directory);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        for (Path file : files.values()) {
            String fileName = file.getFileName().toString();

            // Ignore stray files (e.g. Thumbs.db) players may leave in the installed folder.
            if (!fileName.endsWith(".json")) {
                continue;
            }

            try (Reader reader = Files.newBufferedReader(file)) {
                JsonObject json = GSON.fromJson(reader, JsonObject.class);

                T value = registry.getCodec().decode(JsonOps.INSTANCE, json);

                String valueId = fileName.substring(0, fileName.length() - ".json".length());

                registry.register(Identifier.of(namespace, valueId), value);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }
}
