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
import java.util.Set;

/**
 * {@code config/throwable-blocks.json}: whether throwing needs sneaking, how thrown TNT behaves,
 * whether glowing blocks light up the air they fly through, and which blocks can be thrown. Read once when the server has started (every mod's blocks are registered by then). A
 * missing file is written with the defaults; a broken one is left alone and the defaults are used.
 */
public record Config(boolean sneakToThrow, List<String> throwableBlocks, boolean disableTntFuse,
                     boolean tntExplodeOnImpact, boolean movingLight) {
    public static final String FILE = "throwable-blocks.json";
    static final Logger LOGGER = LoggerFactory.getLogger(ThrowableBlocks.MOD_ID);
    private static final String SNEAK = "sneakToThrow";
    private static final String BLOCKS = "throwableBlocks";
    private static final String NO_FUSE = "disableTntFuse";
    private static final String IMPACT = "tntExplodeOnImpact";
    private static final String LIGHT = "movingLight";
    private static final Set<String> KEYS = Set.of(SNEAK, BLOCKS, NO_FUSE, IMPACT, LIGHT);

    private static volatile @Nullable Config current;

    public Config {
        throwableBlocks = List.copyOf(throwableBlocks);
    }

    /** The TNT and light options at their defaults: no fuse in flight, explodes on impact, moving light on. */
    public Config(boolean sneakToThrow, List<String> throwableBlocks) {
        this(sneakToThrow, throwableBlocks, true, true, true);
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

    /** Plain right-click throws, TNT with no fuse that explodes on impact, and the 34 built-in blocks in table order. */
    static Config defaults() {
        List<String> ids = new ArrayList<>();
        Throwables.defaultIds().forEach(path -> ids.add("minecraft:" + path));
        return new Config(false, ids);
    }

    /**
     * Reads a config; a missing key takes its default, and a key this version doesn't know (a typo,
     * an old option) is logged once and ignored. Throws IllegalArgumentException if it isn't valid.
     */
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
        for (String key : unknownKeys(object)) {
            LOGGER.warn("Unknown key \"{}\" in {}, ignored", key, FILE);
        }
        boolean sneak = bool(object, SNEAK, false);
        boolean noFuse = bool(object, NO_FUSE, true);
        boolean impact = bool(object, IMPACT, true);
        boolean light = bool(object, LIGHT, true);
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
        return new Config(sneak, blocks, noFuse, impact, light);
    }

    /** The keys in the file this version doesn't know, in file order. */
    static List<String> unknownKeys(JsonObject object) {
        return object.keySet().stream().filter(key -> !KEYS.contains(key)).toList();
    }

    /** A true/false key; missing takes {@code fallback}, anything else isn't valid. */
    private static boolean bool(JsonObject object, String key, boolean fallback) {
        if (!object.has(key)) {
            return fallback;
        }
        if (!(object.get(key) instanceof JsonPrimitive primitive) || !primitive.isBoolean()) {
            throw new IllegalArgumentException(key + " must be true or false");
        }
        return primitive.getAsBoolean();
    }

    /** Pretty-printed, one block id per line. */
    String toJson() {
        JsonObject object = new JsonObject();
        object.addProperty(SNEAK, sneakToThrow);
        object.addProperty(NO_FUSE, disableTntFuse);
        object.addProperty(IMPACT, tntExplodeOnImpact);
        object.addProperty(LIGHT, movingLight);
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
