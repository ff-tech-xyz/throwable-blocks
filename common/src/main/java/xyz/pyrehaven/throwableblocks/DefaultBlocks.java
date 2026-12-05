package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Builds the default block list from the running game, so every version gets its own blocks.
 *
 * <p>Listed: every vanilla full-cube block you can hold, every vanilla falling block except
 * scaffolding, and honey. Odd shapes (doors, torches, beds, slabs...) are left out; they land
 * broken or half-placed. All listed blocks can be thrown.
 *
 * <p>The material comes from the game itself: the note-block sound a block makes is vanilla's
 * own "what is this made of" label (stone-like blocks play the bass drum, wood the bass, sand the
 * snare, glass the hat...), and how long it takes to mine separates light from heavier blocks.
 */
public final class DefaultBlocks {
    private static final Config.BlockSettings LIGHT = Config.BlockSettings.DEFAULT;
    private static final Config.BlockSettings NORMAL = LIGHT.withWeight(1.5);
    private static final Config.BlockSettings HEAVY = LIGHT.withWeight(2.5);
    /** Things barely bounce off wool, hay, leaves, moss, snow and sponge. */
    private static final double SOFT = 0.05;
    /** Vanilla slime keeps 80% of a falling thing's speed. */
    private static final double SLIME = 0.8;
    /** Mining time (vanilla "hardness") below which a block counts as light. Dirt and grass are 0.5–0.6, planks 2. */
    private static final float LIGHT_HARDNESS = 0.65F;
    private static final Set<NoteBlockInstrument> HEAVY_MATERIALS = Set.of(
            NoteBlockInstrument.BASEDRUM, // stone, ores, bricks, concrete, terracotta, sandstone, obsidian...
            NoteBlockInstrument.IRON_XYLOPHONE, // iron
            NoteBlockInstrument.BELL, // gold
            NoteBlockInstrument.BIT, // emerald
            NoteBlockInstrument.TRUMPET, NoteBlockInstrument.TRUMPET_EXPOSED, // copper
            NoteBlockInstrument.TRUMPET_WEATHERED, NoteBlockInstrument.TRUMPET_OXIDIZED);
    private static final Set<NoteBlockInstrument> SOFT_MATERIALS = Set.of(
            NoteBlockInstrument.GUITAR, // wool
            NoteBlockInstrument.BANJO); // hay
    private static final Set<String> SOFT_BLOCKS = Set.of(
            "minecraft:moss_block", "minecraft:pale_moss_block", "minecraft:snow_block",
            "minecraft:sponge", "minecraft:wet_sponge");

    private DefaultBlocks() {}

    public static Map<String, Config.BlockSettings> vanilla() {
        Map<String, Config.BlockSettings> blocks = new LinkedHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (id.getNamespace().equals("minecraft") && listed(block)) {
                blocks.put(id.toString(), settings(id.toString(), block));
            }
        }
        return blocks;
    }

    static boolean listed(Block block) {
        if (!(block.asItem() instanceof BlockItem) || block.defaultDestroyTime() < 0) {
            return false; // nothing to throw, or unbreakable (bedrock, barrier, command blocks...)
        }
        if (block instanceof ScaffoldingBlock) {
            return false;
        }
        BlockState state = block.defaultBlockState();
        return block instanceof Fallable || block instanceof HoneyBlock
                || state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    static Config.BlockSettings settings(String id, Block block) {
        Config.BlockSettings special = special(id);
        if (special != null) {
            return special;
        }
        if (block instanceof SlimeBlock) {
            return LIGHT.withBouncy(SLIME);
        }
        if (block instanceof HoneyBlock) {
            return LIGHT.withSticky(true);
        }
        NoteBlockInstrument material = block.defaultBlockState().instrument();
        Config.BlockSettings base = HEAVY_MATERIALS.contains(material) ? HEAVY
                : block.defaultDestroyTime() < LIGHT_HARDNESS || SOFT_MATERIALS.contains(material) ? LIGHT
                : block.defaultDestroyTime() >= 1.5F && material == NoteBlockInstrument.HARP ? HEAVY // diamond, netherite, lapis...
                : NORMAL;
        boolean soft = SOFT_MATERIALS.contains(material) || block instanceof LeavesBlock || SOFT_BLOCKS.contains(id);
        return soft ? base.withBouncy(SOFT) : base;
    }

    /** The falling blocks keep their own hand-tuned feel; damage numbers are vanilla's. */
    private static Config.BlockSettings special(String id) {
        return switch (id) {
            case "minecraft:gravel", "minecraft:suspicious_gravel" -> LIGHT.withWeight(1.2).withSlide(0.85);
            case "minecraft:anvil", "minecraft:chipped_anvil", "minecraft:damaged_anvil" ->
                    LIGHT.withWeight(3.0).withDamage(2.0, 40); // AnvilBlock: 2 per block, max 40
            case "minecraft:dragon_egg" -> LIGHT.withWeight(1.5).withSlide(1.3);
            case "minecraft:pointed_dripstone", "minecraft:sulfur_spike" ->
                    LIGHT.withWeight(1.5).withDamage(6.0, 40).withShatters(true); // a falling stalactite
            case "minecraft:tnt" -> LIGHT.withWeight(1.5); // goes off on first touch
            default -> id.endsWith("_concrete_powder") ? LIGHT.withSlide(0.9).withBouncy(0.1) : null;
        };
    }
}
