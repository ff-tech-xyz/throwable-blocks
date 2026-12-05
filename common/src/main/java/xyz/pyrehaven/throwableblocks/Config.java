package xyz.pyrehaven.throwableblocks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * The one config owner: schema, defaults, reading, checking and the live value.
 *
 * <p>Every setting is optional in the file. Anything left out uses its default, except that a
 * {@code blocks} list in the file replaces the default list completely, so removing a block from
 * it stops that block being throwable.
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
     * One throwable block. {@code weight} 1 is sand: it is thrown at full speed, weight 2 at half
     * speed, and so on. Damage is vanilla's falling-block rule, run by vanilla's own code: whatever
     * the block lands on takes {@code ceil(blocks fallen - 1) * damagePerBlock}, at most
     * {@code maxDamage} (half-hearts). {@code damagePerBlock} 0 means it never hurts, like sand.
     */
    public record BlockSettings(double weight, double damagePerBlock, int maxDamage) {}

    public static final double DEFAULT_WEIGHT = 1.0;
    public static final double DEFAULT_DAMAGE_PER_BLOCK = 0.0;
    /** Vanilla's cap for both anvils and stalactites. */
    public static final int DEFAULT_MAX_DAMAGE = 40;

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Pattern BLOCK_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");
    private static final Set<String> TOP_KEYS =
            Set.of("throwSpeed", "cooldownSeconds", "consumeItem", "tnt", "blocks");
    private static final Set<String> TNT_KEYS = Set.of("explodeOnImpact", "fuseSeconds");
    private static final Set<String> BLOCK_KEYS = Set.of("weight", "damagePerBlock", "maxDamage");
    private static final AtomicReference<Config> ACTIVE = new AtomicReference<>(defaults());

    public Config {
        Objects.requireNonNull(tnt, "tnt");
        blocks = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(blocks, "blocks")));
        check(throwSpeed > 0 && throwSpeed <= 10, "throwSpeed must be above 0 and at most 10");
        check(cooldownSeconds >= 0 && cooldownSeconds <= 3600, "cooldownSeconds must be 0 to 3600");
        check(tnt.fuseSeconds() > 0 && tnt.fuseSeconds() <= 60, "tnt.fuseSeconds must be above 0 and at most 60");
        blocks.forEach((id, settings) -> {
            check(BLOCK_ID.matcher(id).matches(), "\"" + id + "\" is not a block id like minecraft:sand");
            check(settings.weight() > 0 && settings.weight() <= 100,
                    id + ": weight must be above 0 and at most 100");
            check(settings.damagePerBlock() >= 0 && settings.damagePerBlock() <= 1000,
                    id + ": damagePerBlock must be 0 to 1000");
            check(settings.maxDamage() >= 0 && settings.maxDamage() <= 1000,
                    id + ": maxDamage must be 0 to 1000");
        });
    }

    /**
     * The defaults: every block that falls in vanilla, except scaffolding, plus TNT. Damage numbers
     * are vanilla's own: anvils 2 per block (AnvilBlock), dripstone and sulfur spikes 6 per block
     * (a one-block stalactite in SpeleothemBlock), both capped at 40; everything else never hurts.
     */
    public static Config defaults() {
        Map<String, BlockSettings> blocks = new LinkedHashMap<>();
        BlockSettings harmless = new BlockSettings(1.0, 0.0, DEFAULT_MAX_DAMAGE);
        BlockSettings gravelLike = new BlockSettings(1.2, 0.0, DEFAULT_MAX_DAMAGE);
        BlockSettings anvil = new BlockSettings(3.0, 2.0, 40);
        BlockSettings stalactite = new BlockSettings(1.5, 6.0, 40);
        blocks.put("minecraft:sand", harmless);
        blocks.put("minecraft:red_sand", harmless);
        blocks.put("minecraft:gravel", gravelLike);
        blocks.put("minecraft:suspicious_sand", harmless);
        blocks.put("minecraft:suspicious_gravel", gravelLike);
        for (String color : new String[] {"white", "orange", "magenta", "light_blue", "yellow", "lime",
                "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"}) {
            blocks.put("minecraft:" + color + "_concrete_powder", harmless);
        }
        blocks.put("minecraft:anvil", anvil);
        blocks.put("minecraft:chipped_anvil", anvil);
        blocks.put("minecraft:damaged_anvil", anvil);
        blocks.put("minecraft:dragon_egg", new BlockSettings(1.5, 0.0, DEFAULT_MAX_DAMAGE));
        blocks.put("minecraft:pointed_dripstone", stalactite);
        // Added in Minecraft 26.2; skipped quietly on 26.1.
        blocks.put("minecraft:sulfur_spike", stalactite);
        // TNT is thrown lit, not as a falling block, so it has no fall damage of its own.
        blocks.put("minecraft:tnt", new BlockSettings(1.5, 0.0, DEFAULT_MAX_DAMAGE));
        return new Config(1.2, 0.5, true, new Tnt(true, 4.0), blocks);
    }

    public static Config current() {
        return ACTIVE.get();
    }

    /** Start-up load: writes the defaults if there's no file yet, otherwise reads and checks it. */
    public static Config load(Path path) throws IOException {
        Objects.requireNonNull(path, "path");
        Config config;
        if (Files.notExists(path)) {
            config = defaults();
            write(path, config);
        } else {
            config = parse(Files.readString(path, StandardCharsets.UTF_8));
        }
        ACTIVE.set(config);
        return config;
    }

    /** /throwableblocks reload: the old settings stay live if the file has a problem. */
    public static Config reload(Path path) throws IOException {
        Config config = parse(Files.readString(path, StandardCharsets.UTF_8));
        ACTIVE.set(config);
        return config;
    }

    public static Config parse(String text) {
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (JsonParseException failure) {
            throw new IllegalArgumentException("not valid JSON: " + failure.getMessage(), failure);
        }
        check(root.isJsonObject(), "the file must be one JSON object { ... }");
        JsonObject json = root.getAsJsonObject();
        onlyKnownKeys(json, TOP_KEYS, "");
        Config base = defaults();

        Tnt tnt = base.tnt();
        if (json.has("tnt")) {
            JsonObject tntJson = object(json.get("tnt"), "tnt");
            onlyKnownKeys(tntJson, TNT_KEYS, "tnt.");
            tnt = new Tnt(
                    bool(tntJson, "explodeOnImpact", "tnt.", tnt.explodeOnImpact()),
                    number(tntJson, "fuseSeconds", "tnt.", tnt.fuseSeconds()));
        }

        Map<String, BlockSettings> blocks = base.blocks();
        if (json.has("blocks")) {
            blocks = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : object(json.get("blocks"), "blocks").entrySet()) {
                String id = entry.getKey();
                String where = "blocks." + id + ".";
                JsonObject settings = object(entry.getValue(), "blocks." + id);
                onlyKnownKeys(settings, BLOCK_KEYS, where);
                blocks.put(id, new BlockSettings(
                        number(settings, "weight", where, DEFAULT_WEIGHT),
                        number(settings, "damagePerBlock", where, DEFAULT_DAMAGE_PER_BLOCK),
                        wholeNumber(settings, "maxDamage", where, DEFAULT_MAX_DAMAGE)));
            }
        }

        return new Config(
                number(json, "throwSpeed", "", base.throwSpeed()),
                number(json, "cooldownSeconds", "", base.cooldownSeconds()),
                bool(json, "consumeItem", "", base.consumeItem()),
                tnt,
                blocks);
    }

    public String toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("throwSpeed", throwSpeed);
        json.addProperty("cooldownSeconds", cooldownSeconds);
        json.addProperty("consumeItem", consumeItem);
        JsonObject tntJson = new JsonObject();
        tntJson.addProperty("explodeOnImpact", tnt.explodeOnImpact());
        tntJson.addProperty("fuseSeconds", tnt.fuseSeconds());
        json.add("tnt", tntJson);
        JsonObject blocksJson = new JsonObject();
        blocks.forEach((id, settings) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("weight", settings.weight());
            entry.addProperty("damagePerBlock", settings.damagePerBlock());
            entry.addProperty("maxDamage", settings.maxDamage());
            blocksJson.add(id, entry);
        });
        json.add("blocks", blocksJson);
        return JSON.toJson(json) + "\n";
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
