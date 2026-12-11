package org.example.core.registry.loader;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.example.card.Card;
import org.example.client.GamePaths;
import org.example.core.registry.DataRegistry;
import org.example.core.registry.Registry;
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

    public void populateCustomCards(Registry<Card> registry) {
        Path dir = GamePaths.getCustomCardsDirectory();

        try {
            Files.createDirectories(dir);

            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.sorted().toList()) {
                    String fileName = file.getFileName().toString();

                    if (!fileName.endsWith(".json")) {
                        continue;
                    }

                    try (Reader reader = Files.newBufferedReader(file)) {
                        JsonObject json = GSON.fromJson(reader, JsonObject.class);

                        Card card = Card.CODEC.decode(JsonOps.INSTANCE, json);

                        String valueId = fileName.substring(0, fileName.length() - ".json".length());

                        registry.register(Identifier.of("custom", valueId), card);
                    } catch (IOException | RuntimeException e) {
                        System.err.printf("[Cards] Skipping '%s': %s%n", fileName, e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            System.err.printf("[Cards] Could not read '%s': %s%n", dir, e.getMessage());
        }
    }
}
