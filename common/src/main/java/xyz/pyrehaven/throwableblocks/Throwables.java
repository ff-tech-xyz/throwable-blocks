package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which blocks can be thrown, their weight and damage, and the surface rules (slime bounces, honey
 * sticks). The 34 built-in blocks are {@link #defaultIds()}; the blocks actually throwable are the
 * config's list. A few built-in blocks fly their own way ({@link #specialKinds()}); every other
 * block, modded ones too, gets its weight and damage from its hardness. Blocks are
 * looked up by id, never at class-load, because registries aren't filled yet when this class
 * loads on every loader, and some ids (the concrete powders) aren't separate {@code Blocks}
 * fields on every supported version. Until the config loads, the defaults are used.
 */
public final class Throwables {
    /** Base throw speed in blocks per tick; a block flies at this divided by its weight. */
    public static final double THROW_SPEED = 1.2;
    private static final double SLIME_BOUNCE = 0.8;
    private static final List<String> COLOURS = List.of("white", "orange", "magenta", "light_blue", "yellow",
            "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");

    /**
     * How heavy a thrown block is: 1.0 (light, sand) to 3.0 (heavy, anvil). It sets the launch speed
     * ({@link #THROW_SPEED} / weight) and, in {@link Settle}, the wall tap, ice grip and hop; for
     * blocks without a special kind it also sets the damage ({@link Kind#of}). Any block's weight
     * comes from its hardness ({@link #fromHardness}).
     */
    public record Weight(double value) {
        public static final Weight LIGHT = new Weight(1.0);
        public static final Weight NORMAL = new Weight(1.5);
        public static final Weight HEAVY = new Weight(3.0);
        /** Hardness breakpoints of {@link #fromHardness}, as floats so vanilla's 0.5F, 0.6F and 5.0F land exactly on them. */
        static final float SOFT = 0.5F;
        static final float GRAVEL = 0.6F;
        static final float HARD = 5.0F;

        /**
         * A block's weight from its hardness (destroy time): up to 0.5 (sand, powders, glowstone)
         * 1.0; steeply up to 1.5 at 0.6 (gravel); then evenly up to 3.0 at 5.0 (anvil) and 3.0 for
         * anything harder (obsidian) or unbreakable (bedrock, hardness below 0).
         */
        public static Weight fromHardness(float hardness) {
            if (hardness < 0.0F || hardness >= HARD) {
                return HEAVY;
            }
            if (hardness <= SOFT) {
                return LIGHT;
            }
            if (hardness <= GRAVEL) {
                return new Weight(lerp(LIGHT.value, NORMAL.value, (hardness - (double) SOFT) / ((double) GRAVEL - SOFT)));
            }
            return new Weight(lerp(NORMAL.value, HEAVY.value, (hardness - (double) GRAVEL) / ((double) HARD - GRAVEL)));
        }

        /** Launch speed in blocks per tick. */
        public double speed() {
            return THROW_SPEED / value;
        }

        /** As heavy as an anvil: never full-bounces, never hops, cut short on ice. */
        public boolean heavy() {
            return value >= HEAVY.value - 1.0E-9;
        }

        /** 0 at or below {@link #NORMAL}, rising evenly to 1 at {@link #HEAVY}: how far into "hard" it is. */
        double hardShare() {
            return Math.clamp((value - NORMAL.value) / (HEAVY.value - NORMAL.value), 0.0, 1.0);
        }
    }

    static double lerp(double from, double to, double t) {
        return from + (to - from) * t;
    }

    /** How a listed block flies: its weight and vanilla falling-block damage (0 = none). */
    public record Kind(Weight weight, double damagePerBlock, int maxDamage, boolean shatters) {
        /** Damage per block fallen of the heaviest blocks: the anvil's. */
        static final double HEAVY_DAMAGE = 2.0;
        /** Most damage one falling block does (vanilla's cap for anvils and stalactites). */
        static final int MAX_DAMAGE = 40;

        static Kind plain(Weight weight) {
            return new Kind(weight, 0.0, 0, false);
        }

        /**
         * Any block without a special kind: damage by weight, none up to {@link Weight#NORMAL}
         * (sand, gravel, glowstone...), then evenly up to the anvil's 2 per block at {@link Weight#HEAVY}.
         */
        static Kind of(Weight weight) {
            double damage = damagePerBlock(weight);
            return new Kind(weight, damage, damage > 0.0 ? MAX_DAMAGE : 0, false);
        }

        static double damagePerBlock(Weight weight) {
            return HEAVY_DAMAGE * weight.hardShare();
        }
    }

    /** A block's weight from its own hardness (no level needed: the block's default destroy time). */
    static Weight weightOf(Block block) {
        return Weight.fromHardness(block.defaultDestroyTime());
    }

    private static volatile Map<Block, Kind> table;

    private Throwables() {}

    /** The ids (without "minecraft:") of the built-in throwable blocks, in config order. */
    static List<String> defaultIds() {
        List<String> ids = new java.util.ArrayList<>(List.of("sand", "red_sand", "gravel", "suspicious_sand",
                "suspicious_gravel"));
        for (String colour : COLOURS) {
            ids.add(colour + "_concrete_powder");
        }
        ids.addAll(List.of("anvil", "chipped_anvil", "damaged_anvil", "dragon_egg", "tnt", "pointed_dripstone",
                "slime_block", "honey_block", "glowstone", "sea_lantern", "ochre_froglight", "verdant_froglight",
                "pearlescent_froglight"));
        return ids;
    }

    /**
     * Built-in blocks (by id without "minecraft:") that fly their own way whatever their hardness:
     * anvils hurt like vanilla anvils, slime is light so it keeps its full bounce, honey is light and
     * harmless (it sticks, see {@link #sticky}), TNT stays NORMAL, dripstone is a falling stalactite
     * that shatters.
     */
    static Map<String, Kind> specialKinds() {
        Map<String, Kind> ids = new java.util.LinkedHashMap<>();
        Kind anvil = new Kind(Weight.HEAVY, 2.0, 40, false); // AnvilBlock: 2 per block, max 40
        ids.put("anvil", anvil);
        ids.put("chipped_anvil", anvil);
        ids.put("damaged_anvil", anvil);
        ids.put("tnt", Kind.plain(Weight.NORMAL));
        ids.put("pointed_dripstone", new Kind(Weight.NORMAL, 6.0, 40, true)); // a falling stalactite
        ids.put("slime_block", Kind.plain(Weight.LIGHT));
        ids.put("honey_block", Kind.plain(Weight.LIGHT));
        return ids;
    }

    /** How a block with this id flies: its special kind if it is a built-in special, else by its hardness. */
    static Kind kindOf(Identifier id, Block block) {
        Kind special = id.getNamespace().equals("minecraft") ? specialKinds().get(id.getPath()) : null;
        return special != null ? special : Kind.of(weightOf(block));
    }

    /**
     * The built-in throwable blocks and how each flies, in config order. Looks the blocks up, so
     * only once the registries are filled.
     */
    static Map<String, Kind> defaultKinds() {
        Map<String, Kind> kinds = new java.util.LinkedHashMap<>();
        for (String path : defaultIds()) {
            Identifier id = Identifier.withDefaultNamespace(path);
            kinds.put(path, kindOf(id, BuiltInRegistries.BLOCK.getValue(id)));
        }
        return kinds;
    }

    private static Map<Block, Kind> table() {
        Map<Block, Kind> current = table;
        if (current == null) {
            table = current = build(Config.defaults().throwableBlocks());
        }
        return current;
    }

    /** Replaces the throwable blocks with this list of ids (from the config). */
    static void rebuild(List<String> ids) {
        table = build(ids);
    }

    /**
     * A built-in special keeps its own kind; any other block flies by its hardness. Ids that don't
     * parse or name no block are logged once and skipped.
     */
    static Map<Block, Kind> build(List<String> ids) {
        Map<Block, Kind> built = new IdentityHashMap<>();
        for (String id : ids) {
            Identifier key = Identifier.tryParse(id);
            if (key == null || !BuiltInRegistries.BLOCK.containsKey(key)) {
                Config.LOGGER.warn("Unknown block id in {}: \"{}\", skipped", Config.FILE, id);
                continue;
            }
            Block block = BuiltInRegistries.BLOCK.getValue(key);
            built.put(block, kindOf(key, block));
        }
        return built;
    }

    /** How this block flies, or null if it can't be thrown. */
    @Nullable
    public static Kind throwable(Block block) {
        return table().get(block);
    }

    /**
     * Light a thrown block gives off while flying: the light the state being thrown gives off as
     * a placed block (glowstone 15, magma 3, a lit candle 3 per candle...), 0 to 15. Any block,
     * modded ones too; 0 means no moving light.
     */
    public static int lightLevel(BlockState state) {
        return Math.clamp(state.getLightEmission(), 0, 15);
    }

    /**
     * How much speed something thrown keeps when it bounces fully off this block: slime's share for
     * slime, 0 for everything else (those only give the tiny wall bounce, see {@link Settle}).
     */
    public static double bounce(Block block) {
        return block == Blocks.SLIME_BLOCK ? SLIME_BOUNCE : 0.0;
    }

    /** How much speed this block keeps when it bounces off anything (only slime bounces on its own). */
    public static double ownBounce(Block block) {
        return block == Blocks.SLIME_BLOCK ? SLIME_BOUNCE : 0.0;
    }

    /**
     * Sticky: a thrown block of this kind stops dead and is placed on its first collision with
     * anything, and any thrown block that hits it on any face does the same ({@link Settle#sticks}).
     */
    public static boolean sticky(Block block) {
        return block == Blocks.HONEY_BLOCK;
    }
}
