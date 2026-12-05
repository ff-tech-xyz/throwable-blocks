package xyz.pyrehaven.throwableblocks;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The one config owner: schema, reading, checking, writing and the live value.
 *
 * <p>Every setting is optional in the file. Anything left out uses its default, except that a
 * {@code blocks} list in the file replaces the default list completely: a block that isn't listed
 * can't be thrown and is a plain surface. The default list itself comes from {@link DefaultBlocks}.
 */
public record Config(
        double throwSpeed,
        double cooldownSeconds,
        boolean consumeItem,
        Tnt tnt,
        Map<String, BlockSettings> blocks) {

    /** How a thrown TNT goes off. */
    public record Tnt(boolean explodeOnImpact, double fuseSeconds) {}

    /**
     * One block's settings: how it flies and lands when thrown, and how it acts when something
     * thrown hits it. A block entry only lists what differs from {@link #DEFAULT}.
     *
     * @param weight         1 is sand. Throw speed is throwSpeed ÷ weight, and heavier blocks grip
     *                       the ground harder. {@value #HEAVY} or more is heavy: it never bounces,
     *                       and slides (instead of hopping) to a spot where it can be placed.
     * @param bouncy         how bouncy this block is to things that hit it, the same maths as slime:
     *                       they keep this share of their speed, sent back the other way. Slime 0.8.
     * @param sticky         anything thrown that touches this block is placed right there, like honey.
     * @param slide          how far it slides on the ground. 1 is about one block after a flat throw
     *                       on stone; ice and other slippery floors multiply it.
     * @param damagePerBlock vanilla falling-block damage, run by vanilla's own code on every landing:
     *                       ceil(blocks fallen − 1) × damagePerBlock half-hearts. 0 never hurts.
     * @param maxDamage      vanilla's cap on that damage.
     * @param shatters       breaks when it lands and never places, like a falling stalactite.
     * @param throwable      false keeps the block's surface settings but stops it being thrown.
     */
    public record BlockSettings(
            double weight,
            double bouncy,
            boolean sticky,
            double slide,
            double damagePerBlock,
            int maxDamage,
            boolean shatters,
            boolean throwable) {
        /** What an empty entry {} means: a light, throwable, normally bouncy block. */
        public static final BlockSettings DEFAULT =
                new BlockSettings(1.0, 0.15, false, 1.0, 0.0, 40, false, true);

        public boolean heavy() {
            return weight >= HEAVY;
        }

        public BlockSettings withWeight(double value) {
            return new BlockSettings(value, bouncy, sticky, slide, damagePerBlock, maxDamage, shatters, throwable);
        }

        public BlockSettings withBouncy(double value) {
            return new BlockSettings(weight, value, sticky, slide, damagePerBlock, maxDamage, shatters, throwable);
        }

        public BlockSettings withSticky(boolean value) {
            return new BlockSettings(weight, bouncy, value, slide, damagePerBlock, maxDamage, shatters, throwable);
        }

        public BlockSettings withSlide(double value) {
            return new BlockSettings(weight, bouncy, sticky, value, damagePerBlock, maxDamage, shatters, throwable);
        }

        public BlockSettings withDamage(double perBlock, int max) {
            return new BlockSettings(weight, bouncy, sticky, slide, perBlock, max, shatters, throwable);
        }

        public BlockSettings withShatters(boolean value) {
            return new BlockSettings(weight, bouncy, sticky, slide, damagePerBlock, maxDamage, value, throwable);
        }

        public BlockSettings withThrowable(boolean value) {
            return new BlockSettings(weight, bouncy, sticky, slide, damagePerBlock, maxDamage, shatters, value);
        }
    }

    /** Weight at which a block counts as heavy. */
    public static final double HEAVY = 2.0;
    /** A bounce of 1 or more would never die down, so bouncy is capped just below that. */
    public static final double MAX_BOUNCY = 0.95;

    private static final Gson JSON = new Gson();
    private static final Pattern BLOCK_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");
    private static final Set<String> TOP_KEYS =
            Set.of("throwSpeed", "cooldownSeconds", "consumeItem", "tnt", "blocks");
    private static final Set<String> TNT_KEYS = Set.of("explodeOnImpact", "fuseSeconds");
    private static final List<String> BLOCK_KEYS = List.of(
            "weight", "bouncy", "sticky", "slide", "damagePerBlock", "maxDamage", "shatters", "throwable");
    private static final AtomicReference<Config> ACTIVE = new AtomicReference<>();

    public Config {
        Objects.requireNonNull(tnt, "tnt");
        blocks = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(blocks, "blocks")));
        check(throwSpeed > 0 && throwSpeed <= 10, "throwSpeed must be above 0 and at most 10");
        check(cooldownSeconds >= 0 && cooldownSeconds <= 3600, "cooldownSeconds must be 0 to 3600");
        check(tnt.fuseSeconds() > 0 && tnt.fuseSeconds() <= 60, "tnt.fuseSeconds must be above 0 and at most 60");
        blocks.forEach((id, settings) -> {
            check(BLOCK_ID.matcher(id).matches(), "\"" + id + "\" is not a block id like minecraft:sand");
            check(settings.weight() > 0 && settings.weight() <= 100, id + ": weight must be above 0 and at most 100");
            check(settings.bouncy() >= 0 && settings.bouncy() <= MAX_BOUNCY, id + ": bouncy must be 0 to " + MAX_BOUNCY);
            check(settings.slide() > 0 && settings.slide() <= 10, id + ": slide must be above 0 and at most 10");
            check(settings.damagePerBlock() >= 0 && settings.damagePerBlock() <= 1000,
                    id + ": damagePerBlock must be 0 to 1000");
            check(settings.maxDamage() >= 0 && settings.maxDamage() <= 1000, id + ": maxDamage must be 0 to 1000");
        });
    }

    /** The defaults: the general settings plus {@link DefaultBlocks}, read from the running game. */
    public static Config defaults() {
        return new Config(1.2, 0.5, true, new Tnt(true, 4.0), DefaultBlocks.vanilla());
    }

    /** The live config. Null until the server has started and loaded it. */
    public static Config current() {
        return ACTIVE.get();
    }

    /** Server start: writes the defaults if there's no file yet, otherwise reads and checks it. */
    public static Config load(Path path) throws IOException {
        Objects.requireNonNull(path, "path");
        Config config;
        if (Files.notExists(path)) {
            config = defaults();
            write(path, config);
        } else {
            config = parse(Files.readString(path, StandardCharsets.UTF_8), Config::defaults);
        }
        ACTIVE.set(config);
        return config;
    }

    /** /throwableblocks reload: the old settings stay live if the file has a problem. */
    public static Config reload(Path path) throws IOException {
        Config config = parse(Files.readString(path, StandardCharsets.UTF_8), Config::defaults);
        ACTIVE.set(config);
        return config;
    }

    /** Reads a config file's text. The default block list is only built when the file has none. */
    public static Config parse(String text, Supplier<Config> defaults) {
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (JsonParseException failure) {
            throw new IllegalArgumentException("not valid JSON: " + failure.getMessage(), failure);
        }
        check(root.isJsonObject(), "the file must be one JSON object { ... }");
        JsonObject json = root.getAsJsonObject();
        onlyKnownKeys(json, TOP_KEYS, "");

        Tnt tnt = new Tnt(true, 4.0);
        if (json.has("tnt")) {
            JsonObject tntJson = object(json.get("tnt"), "tnt");
            onlyKnownKeys(tntJson, TNT_KEYS, "tnt.");
            tnt = new Tnt(
                    bool(tntJson, "explodeOnImpact", "tnt.", tnt.explodeOnImpact()),
                    number(tntJson, "fuseSeconds", "tnt.", tnt.fuseSeconds()));
        }

        Map<String, BlockSettings> blocks;
        if (json.has("blocks")) {
            blocks = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : object(json.get("blocks"), "blocks").entrySet()) {
                blocks.put(entry.getKey(), blockSettings(entry.getKey(), entry.getValue()));
            }
        } else {
            blocks = defaults.get().blocks();
        }

        return new Config(
                number(json, "throwSpeed", "", 1.2),
                number(json, "cooldownSeconds", "", 0.5),
                bool(json, "consumeItem", "", true),
                tnt,
                blocks);
    }

    private static BlockSettings blockSettings(String id, JsonElement value) {
        String where = "blocks." + id + ".";
        JsonObject json = object(value, "blocks." + id);
        onlyKnownKeys(json, Set.copyOf(BLOCK_KEYS), where);
        BlockSettings fill = BlockSettings.DEFAULT;
        return new BlockSettings(
                number(json, "weight", where, fill.weight()),
                number(json, "bouncy", where, fill.bouncy()),
                bool(json, "sticky", where, fill.sticky()),
                number(json, "slide", where, fill.slide()),
                number(json, "damagePerBlock", where, fill.damagePerBlock()),
                wholeNumber(json, "maxDamage", where, fill.maxDamage()),
                bool(json, "shatters", where, fill.shatters()),
                bool(json, "throwable", where, fill.throwable()));
    }

    /**
     * The file as written to disk: general settings first, then one short line per block listing
     * only what differs from an empty entry.
     */
    public String toJson() {
        StringBuilder out = new StringBuilder("{\n");
        out.append("  \"throwSpeed\": ").append(JSON.toJson(throwSpeed)).append(",\n");
        out.append("  \"cooldownSeconds\": ").append(JSON.toJson(cooldownSeconds)).append(",\n");
        out.append("  \"consumeItem\": ").append(consumeItem).append(",\n");
        out.append("  \"tnt\": { \"explodeOnImpact\": ").append(tnt.explodeOnImpact())
                .append(", \"fuseSeconds\": ").append(JSON.toJson(tnt.fuseSeconds())).append(" },\n");
        out.append("  \"blocks\": {");
        List<String> lines = new ArrayList<>();
        blocks.forEach((id, settings) -> lines.add("    " + JSON.toJson(id) + ": " + compact(settings)));
        out.append(lines.isEmpty() ? "" : "\n" + String.join(",\n", lines) + "\n  ");
        out.append("}\n}\n");
        return out.toString();
    }

    private static String compact(BlockSettings settings) {
        BlockSettings fill = BlockSettings.DEFAULT;
        List<String> parts = new ArrayList<>();
        if (settings.weight() != fill.weight()) parts.add("\"weight\": " + JSON.toJson(settings.weight()));
        if (settings.bouncy() != fill.bouncy()) parts.add("\"bouncy\": " + JSON.toJson(settings.bouncy()));
        if (settings.sticky() != fill.sticky()) parts.add("\"sticky\": " + settings.sticky());
        if (settings.slide() != fill.slide()) parts.add("\"slide\": " + JSON.toJson(settings.slide()));
        if (settings.damagePerBlock() != fill.damagePerBlock()) {
            parts.add("\"damagePerBlock\": " + JSON.toJson(settings.damagePerBlock()));
        }
        if (settings.maxDamage() != fill.maxDamage()) parts.add("\"maxDamage\": " + settings.maxDamage());
        if (settings.shatters() != fill.shatters()) parts.add("\"shatters\": " + settings.shatters());
        if (settings.throwable() != fill.throwable()) parts.add("\"throwable\": " + settings.throwable());
        return parts.isEmpty() ? "{}" : "{ " + String.join(", ", parts) + " }";
    }

    /** Launch speed in blocks per tick: heavier blocks leave the hand slower. */
    public double launchSpeed(BlockSettings settings) {
        return throwSpeed / settings.weight();
    }

    public int cooldownTicks() {
        return (int) Math.round(cooldownSeconds * 20);
    }

    public int fuseTicks() {
        return Math.max(1, (int) Math.round(tnt.fuseSeconds() * 20));
    }

    private static void write(Path path, Config config) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temp, config.toJson(), StandardCharsets.UTF_8);
        Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void onlyKnownKeys(JsonObject json, Set<String> known, String where) {
        for (String key : json.keySet()) {
            check(known.contains(key), "unknown setting \"" + where + key + "\"");
        }
    }

    private static JsonObject object(JsonElement element, String name) {
        check(element.isJsonObject(), name + " must be an object { ... }");
        return element.getAsJsonObject();
    }

    private static double number(JsonObject json, String key, String where, double fallback) {
        if (!json.has(key)) {
            return fallback;
        }
        JsonElement value = json.get(key);
        check(value instanceof JsonPrimitive primitive && primitive.isNumber(), where + key + " must be a number");
        double number = value.getAsDouble();
        check(Double.isFinite(number), where + key + " must be a normal number");
        return number;
    }

    private static int wholeNumber(JsonObject json, String key, String where, int fallback) {
        double number = number(json, key, where, fallback);
        check(number == Math.rint(number) && Math.abs(number) <= 1_000_000, where + key + " must be a whole number");
        return (int) number;
    }

    private static boolean bool(JsonObject json, String key, String where, boolean fallback) {
        if (!json.has(key)) {
            return fallback;
        }
        JsonElement value = json.get(key);
        check(value instanceof JsonPrimitive primitive && primitive.isBoolean(), where + key + " must be true or false");
        return value.getAsBoolean();
    }

    private static void check(boolean ok, String problem) {
        if (!ok) {
            throw new IllegalArgumentException(problem);
        }
    }
}
