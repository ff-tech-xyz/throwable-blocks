package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import xyz.pyrehaven.throwableblocks.mixin.FallingBlockEntityInvoker;

/**
 * The one place a block leaves a player's hand: checks, spawns the vanilla falling block or
 * primed TNT, launches it, then plays the sound, starts the cooldown and uses up the item.
 */
public final class Thrower {
    /** How far in front of the eyes the block appears; the closer spot is tried when a wall is in the way. */
    private static final double[] SPAWN_DISTANCES = {1.0, 0.6};
    /** Height of the falling block / TNT box, used to centre it on the aim line. */
    private static final double HALF_HEIGHT = 0.49;
    /** Vanilla item cooldown after a throw (0.5 s). */
    static final int COOLDOWN_TICKS = 10;
    /** Thrown TNT's fuse (4 s, vanilla's): the fallback with impact on, the only trigger with impact off. */
    static final int TNT_FUSE_TICKS = 80;

    /** How a thrown TNT item behaves, from the config's disableTntFuse and tntExplodeOnImpact. */
    public enum TntMode {
        /** Primed, explodes on impact; the fuse is held in flight and never runs out. */
        HELD_FUSE_IMPACT,
        /** Primed, explodes on impact or when the 4 s fuse runs out. */
        FUSE_AND_IMPACT,
        /** Vanilla primed TNT: flies, lands and rolls, explodes only when the 4 s fuse runs out. */
        FUSE_ONLY,
        /** Not primed at all: flies and lands like any plain block and is placed as a TNT block. */
        PLAIN_BLOCK;

        /** Primed TNT (any mode but a plain block). */
        public boolean primed() {
            return this != PLAIN_BLOCK;
        }

        /** Touching anything or hitting someone sets it off. */
        public boolean explodesOnImpact() {
            return this == HELD_FUSE_IMPACT || this == FUSE_AND_IMPACT;
        }

        /** The fuse never counts down in flight. */
        public boolean fuseHeld() {
            return this == HELD_FUSE_IMPACT;
        }
    }

    private Thrower() {}

    /** Which way thrown TNT behaves for the two config switches. */
    static TntMode tntMode(boolean disableFuse, boolean explodeOnImpact) {
        if (explodeOnImpact) {
            return disableFuse ? TntMode.HELD_FUSE_IMPACT : TntMode.FUSE_AND_IMPACT;
        }
        return disableFuse ? TntMode.PLAIN_BLOCK : TntMode.FUSE_ONLY;
    }

    /**
     * Right-click the air throws (only with sneaking if the config's sneakToThrow is on). Aiming at
     * a block never gets here, so that still places it like vanilla. Nothing before the config has loaded.
     */
    public static InteractionResult tryThrow(ServerPlayer player, InteractionHand hand) {
        Config config = Config.current();
        if (config == null || !mayThrow(config.sneakToThrow(), player.isShiftKeyDown())) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return InteractionResult.PASS;
        }
        Block block = blockItem.getBlock();
        Throwables.Kind kind = Throwables.throwable(block);
        if (kind == null || !player.mayBuild() || carriesData(stack)) {
            return InteractionResult.PASS;
        }
        if (player.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.FAIL;
        }

        ServerLevel level = player.level();
        TntMode tntMode = block instanceof TntBlock
                ? tntMode(config.disableTntFuse(), config.tntExplodeOnImpact()) : null;
        // The launch is worked out first, so the block is turned to its flight before it exists.
        Vec3 aim = player.getLookAngle().scale(kind.weight().speed());
        Vec3 carried = player.getKnownMovement();
        Vec3 launch = aim.add(carried.x, player.onGround() ? 0 : carried.y, carried.z);
        BlockState flying = Orient.toFlight(fallingState(block), launch);
        Entity thrown = create(level, player, flying, kind, tntMode);
        if (!placeInFront(level, player, thrown)) {
            return InteractionResult.PASS;
        }
        thrown.setDeltaMovement(launch);
        ThrownState state = new ThrownState(player.getUUID(),
                thrown instanceof FallingBlockEntity ? Throwables.lightLevel(flying) : 0,
                thrown instanceof PrimedTnt ? tntMode : null);
        ((ThrownEntity) thrown).throwableBlocks$setThrown(state);
        if (thrown instanceof FallingBlockEntity falling) {
            // Before the falling block is added, so its spawn packet already hides it behind the display.
            ThrowDisplay.attach(level, falling, falling.getBlockState(), state);
        }
        if (!level.addFreshEntity(thrown)) {
            ThrowDisplay.release(state);
        }

        playThrowSound(level, player, thrown);
        player.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
        stack.consume(1, player);
        return InteractionResult.SUCCESS_SERVER;
    }

    /** sneakToThrow off: any right-click throws. On: only while sneaking. */
    static boolean mayThrow(boolean sneakToThrow, boolean sneaking) {
        return !sneakToThrow || sneaking;
    }

    /** A shulker box, chest or similar with stuff saved in the item would lose it when it lands. */
    private static boolean carriesData(ItemStack stack) {
        return stack.has(DataComponents.BLOCK_ENTITY_DATA) || stack.has(DataComponents.CONTAINER);
    }

    /**
     * {@code flying} is the block as it flies (already turned); {@code tntMode} is null for anything
     * but TNT; TNT as a plain block flies like any other block.
     */
    private static Entity create(ServerLevel level, ServerPlayer player, BlockState flying, Throwables.Kind kind,
                                 @Nullable TntMode tntMode) {
        Vec3 eyes = player.getEyePosition();
        if (tntMode != null && tntMode.primed()) {
            PrimedTnt tnt = new PrimedTnt(level, eyes.x, eyes.y, eyes.z, player);
            tnt.setFuse(TNT_FUSE_TICKS);
            return tnt;
        }
        FallingBlockEntity falling = FallingBlockEntityInvoker.throwableBlocks$create(
                level, eyes.x, eyes.y, eyes.z, flying);
        if (hurtsEntities(kind)) {
            // Turns on vanilla's own falling-block damage, the same switch AnvilBlock and
            // stalactites use, so the maths and damage type are exactly vanilla's (and anvils
            // still chip on landing: vanilla only does that for a falling block that hurts).
            falling.setHurtsEntities((float) kind.damagePerBlock(), kind.maxDamage());
        }
        return falling;
    }

    /** Whether a thrown falling block of this kind turns on vanilla's falling-block damage. */
    static boolean hurtsEntities(Throwables.Kind kind) {
        return kind.damagePerBlock() > 0;
    }

    /**
     * The block as it flies before it is turned to its flight ({@link Orient#toFlight}): its default
     * state, and for spikes (pointed dripstone, or any block with a tip direction) a tip pointing
     * down, like a vanilla falling stalactite.
     */
    static BlockState fallingState(Block block) {
        return Orient.pointDown(block.defaultBlockState());
    }

    /** Sets a property by its saved name and value; the state is unchanged if either doesn't exist. */
    static BlockState withNamed(BlockState state, String property, String value) {
        Property<?> found = state.getBlock().getStateDefinition().getProperty(property);
        return found == null ? state : withValue(state, found, value);
    }

    private static <T extends Comparable<T>> BlockState withValue(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(parsed -> state.setValue(property, parsed)).orElse(state);
    }

    /** Moves the new entity onto the aim line in front of the player; false if a wall leaves no room. */
    private static boolean placeInFront(ServerLevel level, ServerPlayer player, Entity thrown) {
        Vec3 eyes = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        for (double distance : SPAWN_DISTANCES) {
            Vec3 centre = eyes.add(look.scale(distance));
            thrown.setPos(centre.x, centre.y - HALF_HEIGHT, centre.z);
            if (level.noCollision(thrown)) {
                return true;
            }
        }
        return false;
    }

    private static void playThrowSound(ServerLevel level, ServerPlayer player, Entity thrown) {
        if (thrown instanceof PrimedTnt) {
            level.playSound(null, thrown.getX(), thrown.getY(), thrown.getZ(),
                    SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.gameEvent(player, GameEvent.PRIME_FUSE, thrown.position());
        } else if (thrown instanceof FallingBlockEntity) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.5F,
                    0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        }
    }
}
