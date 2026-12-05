package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The fixed list of throwable blocks, their weight class and damage, and the surface rules
 * (slime bounces, honey sticks). No config. Blocks are looked up by id on first use, because
 * registries aren't filled yet when this class loads on every loader, and some ids (the concrete
 * powders) aren't separate {@code Blocks} fields on every supported version.
 */
public final class Throwables {
    /** Base throw speed in blocks per tick; a block flies at this divided by its weight. */
    public static final double THROW_SPEED = 1.2;
    private static final double SLIME_BOUNCE = 0.8;
    private static final double SURFACE_BOUNCE = 0.15;
    private static final List<String> COLOURS = List.of("white", "orange", "magenta", "light_blue", "yellow",
            "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");
    /** Blocks that glow while they fly (their own vanilla light level). */
    static final Set<String> GLOWING = Set.of("glowstone", "sea_lantern",
            "ochre_froglight", "verdant_froglight", "pearlescent_froglight");

    public enum Weight {
        LIGHT(1.0), NORMAL(1.5), HEAVY(3.0);

        private final double value;

        Weight(double value) {
            this.value = value;
        }

        public double value() {
            return value;
        }

        public double speed() {
            return THROW_SPEED / value;
        }

        public boolean heavy() {
            return this == HEAVY;
        }
    }

    /** How a listed block flies: weight class and vanilla falling-block damage (0 = none). */
    public record Kind(Weight weight, double damagePerBlock, int maxDamage, boolean shatters) {
        static Kind plain(Weight weight) {
            return new Kind(weight, 0.0, 0, false);
        }
    }

    private static volatile Map<Block, Kind> table;

    private Throwables() {}

    /** The ids (without "minecraft:") of every throwable block and how each flies. */
    static Map<String, Kind> ids() {
        Map<String, Kind> ids = new java.util.LinkedHashMap<>();
        ids.put("sand", Kind.plain(Weight.LIGHT));
        ids.put("red_sand", Kind.plain(Weight.LIGHT));
        ids.put("gravel", Kind.plain(Weight.NORMAL));
        ids.put("suspicious_sand", Kind.plain(Weight.LIGHT));
        ids.put("suspicious_gravel", Kind.plain(Weight.NORMAL));
        for (String colour : COLOURS) {
            ids.put(colour + "_concrete_powder", Kind.plain(Weight.LIGHT));
        }
        Kind anvil = new Kind(Weight.HEAVY, 2.0, 40, false); // AnvilBlock: 2 per block, max 40
        ids.put("anvil", anvil);
        ids.put("chipped_anvil", anvil);
        ids.put("damaged_anvil", anvil);
        ids.put("dragon_egg", Kind.plain(Weight.NORMAL));
        ids.put("tnt", Kind.plain(Weight.NORMAL));
        ids.put("pointed_dripstone", new Kind(Weight.NORMAL, 6.0, 40, true)); // a falling stalactite
        ids.put("slime_block", Kind.plain(Weight.LIGHT));
        for (String glowing : GLOWING) {
            ids.put(glowing, Kind.plain(Weight.LIGHT));
        }
        return ids;
    }

    private static Map<Block, Kind> table() {
        Map<Block, Kind> current = table;
        if (current == null) {
            Map<Block, Kind> built = new IdentityHashMap<>();
            ids().forEach((id, kind) -> {
                Identifier key = Identifier.withDefaultNamespace(id);
                if (BuiltInRegistries.BLOCK.containsKey(key)) {
                    built.put(BuiltInRegistries.BLOCK.getValue(key), kind);
                }
            });
            table = current = built;
        }
        return current;
    }

    /** How this block flies, or null if it can't be thrown. */
    @Nullable
    public static Kind throwable(Block block) {
        return table().get(block);
    }

    /** Light the block gives off while flying: its own vanilla light level for the glowing ones, else 0. */
    public static int lightLevel(Block block) {
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        boolean glows = GLOWING.contains(path) && table().containsKey(block);
        return glows ? block.defaultBlockState().getLightEmission() : 0;
    }

    /** How much speed something thrown keeps when it bounces off this block. */
    public static double bounce(Block block) {
        return block == Blocks.SLIME_BLOCK ? SLIME_BOUNCE : SURFACE_BOUNCE;
    }

    /** How much speed this block keeps when it bounces off anything (only slime bounces on its own). */
    public static double ownBounce(Block block) {
        return block == Blocks.SLIME_BLOCK ? SLIME_BOUNCE : 0.0;
    }

    /** Touching this places a thrown block right there. */
    public static boolean sticky(Block block) {
        return block == Blocks.HONEY_BLOCK;
    }
}
