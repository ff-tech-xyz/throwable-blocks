package xyz.pyrehaven.throwableblocks;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code config/throwable-blocks.json}: whether throwing needs sneaking, and which blocks can be
 * thrown. Read once when the server has started (every mod's blocks are registered by then). A
 * missing file is written with the defaults; a broken one is left alone and the defaults are used.
 */
public record Config(boolean sneakToThrow, List<String> throwableBlocks) {
    public static final String FILE = "throwable-blocks.json";
    static final Logger LOGGER = LoggerFactory.getLogger("throwable-blocks");
    private static final String SNEAK = "sneakToThrow";
    private static final String BLOCKS = "throwableBlocks";

    private static volatile @Nullable Config current;

    public Config {
        throwableBlocks = List.copyOf(throwableBlocks);
    }

    /** The loaded config, or null before the server has started. */
    @Nullable
    public static Config current() {
        return current;
    }

    /** Makes this the config in use and rebuilds the throwable table from its list. */
    static void use(Config config) {
        Throwables.rebuild(config.throwableBlocks());
        current = config;
    }

    /** Plain right-click throws, and the 33 built-in blocks, in their table order. */
    static Config defaults() {
        List<String> ids = new ArrayList<>();
        Throwables.defaultKinds().keySet().forEach(path -> ids.add("minecraft:" + path));
        return new Config(false, ids);
    }

    /** Reads a config; a missing key takes its default. Throws IllegalArgumentException if it isn't valid. */
    static Config parse(String json) {
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("not valid JSON: " + e.getMessage(), e);
        }
        if (!root.isJsonObject()) {
            throw new IllegalArgumentException("expected a JSON object at the top");
        }
        JsonObject object = root.getAsJsonObject();
        boolean sneak = false;
        if (object.has(SNEAK)) {
            JsonElement value = object.get(SNEAK);
            if (!(value instanceof JsonPrimitive primitive) || !primitive.isBoolean()) {
                throw new IllegalArgumentException(SNEAK + " must be true or false");
            }
            sneak = primitive.getAsBoolean();
        }
        List<String> blocks = defaults().throwableBlocks();
        if (object.has(BLOCKS)) {
            JsonElement value = object.get(BLOCKS);
            if (!value.isJsonArray()) {
                throw new IllegalArgumentException(BLOCKS + " must be a list of block ids");
            }
            blocks = new ArrayList<>();
            for (JsonElement entry : value.getAsJsonArray()) {
                if (!(entry instanceof JsonPrimitive primitive) || !primitive.isString()) {
                    throw new IllegalArgumentException(BLOCKS + " must only hold block ids in quotes, found " + entry);
                }
                blocks.add(primitive.getAsString());
            }
        }
        return new Config(sneak, blocks);
    }

    /** Pretty-printed, one block id per line. */
    String toJson() {
        JsonObject object = new JsonObject();
        object.addProperty(SNEAK, sneakToThrow);
        JsonArray blocks = new JsonArray();
        throwableBlocks.forEach(blocks::add);
        object.add(BLOCKS, blocks);
        return new GsonBuilder().setPrettyPrinting().create().toJson(object) + "\n";
    }

    /**
     * Reads the file. Missing: writes the defaults and uses them. Unreadable or invalid: logs why and
     * uses the defaults without touching the file.
     */
    static Config load(Path file) {
        if (!Files.exists(file)) {
            Config defaults = defaults();
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
                Files.writeString(file, defaults.toJson(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                LOGGER.warn("Couldn't write the default config {}: {}", file, e.toString());
            }
            return defaults;
        }
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.warn("Couldn't use the config {} ({}); using the defaults, the file is left as it is", file,
                    e.getMessage());
            return defaults();
        }
    }
}
