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
     * One throwable block. Every setting is optional in the file; {@link #DEFAULT} fills the gaps.
     *
     * @param weight         1 is sand. Throw speed is throwSpeed ÷ weight, and heavier blocks grip
     *                       the ground harder (slide loss grows with √weight).
     * @param damagePerBlock vanilla falling-block damage, run by vanilla's own code on every landing:
     *                       ceil(blocks fallen − 1) × damagePerBlock half-hearts. 0 never hurts.
     * @param maxDamage      vanilla's cap on that damage.
     * @param slide          how far it slides on the ground. 1 is about one block after a flat
     *                       throw on stone; ice and other slippery blocks multiply it.
     * @param bounce         share of its speed kept when it hits a wall, floor or ceiling.
     * @param slimeBounce    share of its speed kept when it hits slime.
     * @param sticksToHoney  places itself the moment it touches honey, floor or side.
     * @param shatters       breaks when it lands and never places, like a falling stalactite.
     */
    public record BlockSettings(
            double weight,
            double damagePerBlock,
            int maxDamage,
            double slide,
            double bounce,
            double slimeBounce,
            boolean sticksToHoney,
            boolean shatters) {
        /** What a block entry gets for any setting it leaves out. */
        public static final BlockSettings DEFAULT =
                new BlockSettings(1.0, 0.0, 40, 1.0, 0.15, 0.8, true, false);

        public BlockSettings withWeight(double newWeight) {
            return new BlockSettings(newWeight, damagePerBlock, maxDamage, slide, bounce, slimeBounce, sticksToHoney, shatters);
        }

        public BlockSettings withDamage(double newDamagePerBlock, int newMaxDamage) {
            return new BlockSettings(weight, newDamagePerBlock, newMaxDamage, slide, bounce, slimeBounce, sticksToHoney, shatters);
        }

        public BlockSettings withMovement(double newSlide, double newBounce, double newSlimeBounce) {
            return new BlockSettings(weight, damagePerBlock, maxDamage, newSlide, newBounce, newSlimeBounce, sticksToHoney, shatters);
        }

        public BlockSettings shattering() {
            return new BlockSettings(weight, damagePerBlock, maxDamage, slide, 0.0, 0.0, false, true);
        }
    }

    /** A bounce of 1 or more would never die down, so bounces are capped just below that. */
    public static final double MAX_BOUNCE = 0.95;

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Pattern BLOCK_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");
    private static final Set<String> TOP_KEYS =
            Set.of("throwSpeed", "cooldownSeconds", "consumeItem", "tnt", "blocks");
    private static final Set<String> TNT_KEYS = Set.of("explodeOnImpact", "fuseSeconds");
    private static final Set<String> BLOCK_KEYS = Set.of(
            "weight", "damagePerBlock", "maxDamage", "slide", "bounce", "slimeBounce", "sticksToHoney", "shatters");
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
            check(settings.slide() > 0 && settings.slide() <= 10, id + ": slide must be above 0 and at most 10");
            check(settings.bounce() >= 0 && settings.bounce() <= MAX_BOUNCE,
                    id + ": bounce must be 0 to " + MAX_BOUNCE);
            check(settings.slimeBounce() >= 0 && settings.slimeBounce() <= MAX_BOUNCE,
                    id + ": slimeBounce must be 0 to " + MAX_BOUNCE);
        });
    }

    /**
     * The defaults: every block that falls in vanilla, except scaffolding, plus TNT.
     *
     * <p>Damage numbers are vanilla's own: anvils 2 per block (AnvilBlock), dripstone and sulfur
     * spikes 6 per block (a one-block stalactite in SpeleothemBlock), both capped at 40; everything
     * else never hurts. Movement: sand is the baseline (slides about a block, keeps 15% on a bounce,
     * 80% on slime). Gravel is a bit grippier, powder is soft and bounces less, the smooth dragon egg
     * rolls further and bounces more, and anvils barely bounce (their weight already makes them
     * stop fast). Spikes shatter on landing like falling stalactites.
     */
    public static Config defaults() {
        Map<String, BlockSettings> blocks = new LinkedHashMap<>();
        BlockSettings sand = BlockSettings.DEFAULT;
        BlockSettings gravel = BlockSettings.DEFAULT.withWeight(1.2).withMovement(0.85, 0.15, 0.8);
        BlockSettings powder = BlockSettings.DEFAULT.withMovement(0.9, 0.1, 0.75);
        BlockSettings anvil = BlockSettings.DEFAULT.withWeight(3.0).withDamage(2.0, 40).withMovement(1.0, 0.05, 0.5);
        BlockSettings spike = BlockSettings.DEFAULT.withWeight(1.5).withDamage(6.0, 40).shattering();
        blocks.put("minecraft:sand", sand);
        blocks.put("minecraft:red_sand", sand);
        blocks.put("minecraft:gravel", gravel);
        blocks.put("minecraft:suspicious_sand", sand);
        blocks.put("minecraft:suspicious_gravel", gravel);
        for (String color : new String[] {"white", "orange", "magenta", "light_blue", "yellow", "lime",
                "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"}) {
            blocks.put("minecraft:" + color + "_concrete_powder", powder);
        }
        blocks.put("minecraft:anvil", anvil);
        blocks.put("minecraft:chipped_anvil", anvil);
        blocks.put("minecraft:damaged_anvil", anvil);
        blocks.put("minecraft:dragon_egg", BlockSettings.DEFAULT.withWeight(1.5).withMovement(1.3, 0.3, 0.85));
        blocks.put("minecraft:pointed_dripstone", spike);
        // Added in Minecraft 26.2; skipped quietly on 26.1.
        blocks.put("minecraft:sulfur_spike", spike);
        // TNT is thrown lit and goes off on first touch, so only its weight is used.
        blocks.put("minecraft:tnt", BlockSettings.DEFAULT.withWeight(1.5));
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
                BlockSettings fill = BlockSettings.DEFAULT;
                blocks.put(id, new BlockSettings(
                        number(settings, "weight", where, fill.weight()),
                        number(settings, "damagePerBlock", where, fill.damagePerBlock()),
                        wholeNumber(settings, "maxDamage", where, fill.maxDamage()),
                        number(settings, "slide", where, fill.slide()),
                        number(settings, "bounce", where, fill.bounce()),
                        number(settings, "slimeBounce", where, fill.slimeBounce()),
                        bool(settings, "sticksToHoney", where, fill.sticksToHoney()),
                        bool(settings, "shatters", where, fill.shatters())));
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
            entry.addProperty("slide", settings.slide());
            entry.addProperty("bounce", settings.bounce());
            entry.addProperty("slimeBounce", settings.slimeBounce());
            entry.addProperty("sticksToHoney", settings.sticksToHoney());
            entry.addProperty("shatters", settings.shatters());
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
