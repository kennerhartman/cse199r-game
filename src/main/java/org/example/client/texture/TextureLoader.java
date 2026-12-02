package org.example.client.texture;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.example.core.resource.GameResources;
import org.example.core.serializer.JsonOps;
import org.example.util.Identifier;
import org.jetbrains.annotations.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.raylib.Raylib;

public class TextureLoader {
    private static final Gson GSON = new Gson();

    public static Map<Identifier, UploadedTexture.@Nullable TextureMetadata> prepare() {
        Map<Identifier, UploadedTexture.@Nullable TextureMetadata> textures = new HashMap<>();

        Map<String, Path> files;

        try {
            files = GameResources.walk("assets");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        for (Map.Entry<String, Path> entry : files.entrySet()) {
            String assetPath = entry.getKey();

            // Only images are textures; the .png.json files next to them are metadata.
            if (!assetPath.endsWith(".png")) {
                continue;
            }

            String cleanAssetPath = assetPath.substring("assets/".length());
            String[] segments = cleanAssetPath.split("/");

            String namespace = segments[0];

            int texturesDirIndex = cleanAssetPath.indexOf("textures/");

            if (texturesDirIndex == -1) {
                continue;
            }

            String textureLocation = cleanAssetPath.substring(texturesDirIndex + "textures/".length());

            UploadedTexture.TextureMetadata metadata = null;
            Path metadataFile = files.get(assetPath + ".json");

            if (metadataFile != null) {
                try (Reader reader = Files.newBufferedReader(metadataFile)) {
                    JsonElement element = GSON.fromJson(reader, JsonElement.class);
                    metadata = UploadedTexture.CODEC.decode(JsonOps.INSTANCE, element);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }

            textures.put(Identifier.of(namespace, textureLocation), metadata);
        }

        return textures;
    }

    public static Map<Identifier, UploadedTexture> upload(Map<Identifier, UploadedTexture.@Nullable TextureMetadata> textureIds) {
        Map<Identifier, UploadedTexture> textures = new HashMap<>();

        for  (Map.Entry<Identifier, UploadedTexture.@Nullable TextureMetadata> entry : textureIds.entrySet()) {
            Identifier textureId = entry.getKey();

            String location = String.format("assets/%s/textures/%s", textureId.namespace, textureId.path);

            try (InputStream inputStream = GameResources.open(location)) {
                if (inputStream == null) {
                    throw new RuntimeException("Resource file not found: " + location);
                }

                byte[] bytes = inputStream.readAllBytes();

                Raylib.Image image = Raylib.LoadImageFromMemory(".png", bytes, bytes.length);
                Raylib.Texture texture = Raylib.LoadTextureFromImage(image);
                Raylib.UnloadImage(image);

                if (entry.getValue() == null) {
                    textures.put(textureId, new UploadedTexture(texture, UploadedTexture.TextureType.NONE, null));
                } else {
                    textures.put(textureId, new UploadedTexture(texture, entry.getValue().type(), entry.getValue()));
                }
            } catch (IOException e) {
                throw new RuntimeException("Failed to read texture asset from resources", e);
            }
        }

        return textures;
    }
}
