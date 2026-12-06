package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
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
    /** Fallback fuse for thrown TNT that never touches anything (4 s). */
    static final int TNT_FUSE_TICKS = 80;

    private Thrower() {}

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
        Entity thrown = create(level, player, block, kind);
        if (!placeInFront(level, player, thrown)) {
            return InteractionResult.PASS;
        }

        Vec3 aim = player.getLookAngle().scale(kind.weight().speed());
        Vec3 carried = player.getKnownMovement();
        thrown.setDeltaMovement(aim.add(carried.x, player.onGround() ? 0 : carried.y, carried.z));
        ThrownState state = new ThrownState(player.getUUID(), Throwables.lightLevel(block));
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

    private static Entity create(
            ServerLevel level, ServerPlayer player, Block block, Throwables.Kind kind) {
        Vec3 eyes = player.getEyePosition();
        if (block instanceof TntBlock) {
            PrimedTnt tnt = new PrimedTnt(level, eyes.x, eyes.y, eyes.z, player);
            tnt.setFuse(TNT_FUSE_TICKS);
            return tnt;
        }
        FallingBlockEntity falling = FallingBlockEntityInvoker.throwableBlocks$create(
                level, eyes.x, eyes.y, eyes.z, fallingState(block));
        if (kind.damagePerBlock() > 0) {
            // Turns on vanilla's own falling-block damage, the same switch AnvilBlock and
            // stalactites use, so the maths and damage type are exactly vanilla's.
            falling.setHurtsEntities((float) kind.damagePerBlock(), kind.maxDamage());
        }
        return falling;
    }

    /**
     * The block as it flies. Spikes (pointed dripstone, or any block with a tip direction) are a
     * tip pointing down, like a vanilla falling stalactite. The thickness is set by its name
     * ("thickness" = "tip"), because its property class was renamed between supported versions.
     */
    static BlockState fallingState(Block block) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.VERTICAL_DIRECTION)) {
            state = state.setValue(BlockStateProperties.VERTICAL_DIRECTION, Direction.DOWN);
            state = withNamed(state, "thickness", "tip");
        }
        return state;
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
