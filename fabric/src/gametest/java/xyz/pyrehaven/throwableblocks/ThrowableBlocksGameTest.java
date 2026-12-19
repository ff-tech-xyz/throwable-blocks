package xyz.pyrehaven.throwableblocks;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import xyz.pyrehaven.throwableblocks.mixin.FallingBlockEntityInvoker;

import java.util.UUID;

/**
 * In-world checks on a game-test server: a thrown block dropped onto a stone floor, the way Thrower
 * makes one (a vanilla falling block carrying a ThrownState), then what the world looks like.
 */
public final class ThrowableBlocksGameTest {
    /** Where the thrown block lands: the floor is y 0, it lands in y 1. */
    private static final BlockPos LANDING = new BlockPos(3, 1, 3);
    private static final int FLOOR = 7;

    @GameTest(maxTicks = 100)
    public void aThrownBlockLandsAndIsPlaced(GameTestHelper helper) {
        ServerPlayer player = builder(helper);
        drop(helper, Blocks.SAND.defaultBlockState(), player.getUUID());
        helper.succeedWhenBlockPresent(Blocks.SAND, LANDING);
    }

    @GameTest(maxTicks = 100)
    public void anOfflineThrowersBlockDropsAsAnItem(GameTestHelper helper) {
        floor(helper);
        drop(helper, Blocks.SAND.defaultBlockState(), UUID.randomUUID());
        helper.succeedWhen(() -> {
            noThrownBlocks(helper);
            assertBlock(helper, Blocks.AIR, LANDING);
            helper.assertItemEntityPresent(Blocks.SAND.asItem());
        });
    }

    @GameTest(maxTicks = 100)
    public void aThrowerWhoMayNotBuildGetsAnItem(GameTestHelper helper) {
        ServerPlayer player = builder(helper);
        player.setGameMode(GameType.ADVENTURE);
        drop(helper, Blocks.SAND.defaultBlockState(), player.getUUID());
        helper.succeedWhen(() -> {
            noThrownBlocks(helper);
            assertBlock(helper, Blocks.AIR, LANDING);
            helper.assertItemEntityPresent(Blocks.SAND.asItem());
        });
    }

    @GameTest(maxTicks = 100)
    public void theMovingLightFliesAndIsGoneAfterLanding(GameTestHelper helper) {
        ServerPlayer player = builder(helper);
        drop(helper, Blocks.GLOWSTONE.defaultBlockState(), player.getUUID());
        boolean[] sawLight = {false};
        helper.onEachTick(() -> sawLight[0] |= lights(helper) > 0);
        helper.succeedWhen(() -> {
            assertBlock(helper, Blocks.GLOWSTONE, LANDING);
            check(helper, sawLight[0], "no light while it flew");
            noLights(helper);
        });
    }

    /** Its own environment, so its own batch: it turns the moving light off for the whole server. */
    @GameTest(maxTicks = 100, environment = "throwable-blocks-gametest:light_off")
    public void withMovingLightOffNoLightIsPlaced(GameTestHelper helper) {
        ServerPlayer player = builder(helper);
        Config before = Config.current();
        Config.use(new Config(false, before.throwableBlocks(), true, true, false));
        drop(helper, Blocks.GLOWSTONE.defaultBlockState(), player.getUUID());
        helper.onEachTick(() -> {
            if (lights(helper) > 0) {
                Config.use(before);
                helper.fail(Component.literal("a light block appeared with movingLight off"), LANDING);
            }
        });
        helper.succeedWhen(() -> {
            assertBlock(helper, Blocks.GLOWSTONE, LANDING);
            Config.use(before);
        });
    }

    /** A pointable block flies as a block display, which is discarded at a tick end once the block has landed. */
    @GameTest(maxTicks = 100)
    public void theDisplayIsGoneAfterLanding(GameTestHelper helper) {
        ServerPlayer player = builder(helper);
        drop(helper, Blocks.END_ROD.defaultBlockState(), player.getUUID());
        boolean[] sawDisplay = {false};
        helper.onEachTick(() -> sawDisplay[0] |= !helper.getEntities(EntityTypes.BLOCK_DISPLAY).isEmpty());
        helper.succeedWhen(() -> {
            assertBlock(helper, Blocks.END_ROD, LANDING);
            check(helper, sawDisplay[0], "no display while it flew");
            check(helper, helper.getEntities(EntityTypes.BLOCK_DISPLAY).isEmpty(), "display still there");
            check(helper, ThrowDisplay.PENDING.isEmpty(), "displays still queued");
        });
    }

    @GameTest(maxTicks = 100)
    public void aDoorLandsAsBothHalves(GameTestHelper helper) {
        ServerPlayer player = builder(helper);
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        drop(helper, door, player.getUUID());
        helper.succeedWhen(() -> {
            BlockState lower = helper.getBlockState(LANDING);
            BlockState upper = helper.getBlockState(LANDING.above());
            check(helper, lower.is(Blocks.OAK_DOOR) && lower.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER,
                    "lower half " + lower);
            check(helper, upper.is(Blocks.OAK_DOOR) && upper.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER,
                    "upper half " + upper);
        });
    }

    @GameTest(maxTicks = 100)
    public void aBedLandsAsBothHalvesHeadFirst(GameTestHelper helper) {
        ServerPlayer player = builder(helper);
        Block bed = Blocks.BED.red();
        BlockState foot = bed.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        drop(helper, foot, player.getUUID());
        helper.succeedWhen(() -> {
            BlockState placed = helper.getBlockState(LANDING);
            BlockState head = helper.getBlockState(LANDING.east());
            check(helper, placed.is(bed) && placed.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT, "foot " + placed);
            check(helper, head.is(bed) && head.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD, "head " + head);
        });
    }

    @GameTest(maxTicks = 100)
    public void aDoorWithNoRoomForItsTopDropsAsAnItem(GameTestHelper helper) {
        ServerPlayer player = builder(helper);
        // A ceiling right over the floor: nowhere nearby has room for both halves.
        for (int x = 0; x < FLOOR; x++) {
            for (int z = 0; z < FLOOR; z++) {
                helper.setBlock(x, 2, z, Blocks.GLASS);
            }
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        drop(helper, door, player.getUUID(), new Vec3(3.5, 1.2, 3.5));
        helper.succeedWhen(() -> {
            noThrownBlocks(helper);
            assertBlock(helper, Blocks.AIR, LANDING);
            helper.assertItemEntityPresent(Blocks.OAK_DOOR.asItem());
        });
    }

    /** A stone floor and an online player who may build. */
    private static ServerPlayer builder(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < FLOOR; x++) {
            for (int z = 0; z < FLOOR; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
    }

    private static void drop(GameTestHelper helper, BlockState state, UUID owner) {
        drop(helper, state, owner, new Vec3(3.5, 4.0, 3.5));
    }

    /** A thrown block, the way Thrower makes one, still at {@code at} (relative to the test). */
    private static void drop(GameTestHelper helper, BlockState state, UUID owner, Vec3 at) {
        ServerLevel level = helper.getLevel();
        Vec3 pos = helper.absoluteVec(at);
        FallingBlockEntity falling = FallingBlockEntityInvoker.throwableBlocks$create(level, pos.x, pos.y, pos.z, state);
        ThrownState thrown = new ThrownState(owner, Throwables.lightLevel(state));
        ((ThrownEntity) falling).throwableBlocks$setThrown(thrown);
        ThrowDisplay.attach(level, falling, state, thrown);
        level.addFreshEntity(falling);
    }

    private static void noThrownBlocks(GameTestHelper helper) {
        check(helper, helper.getEntities(EntityTypes.FALLING_BLOCK).isEmpty(), "still flying");
    }

    private static void noLights(GameTestHelper helper) {
        int lights = lights(helper);
        check(helper, lights == 0, lights + " light blocks left");
    }

    private static int lights(GameTestHelper helper) {
        int lights = 0;
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, FLOOR - 1, 6, FLOOR - 1)) {
            if (helper.getBlockState(pos).is(Blocks.LIGHT)) {
                lights++;
            }
        }
        return lights;
    }

    private static void assertBlock(GameTestHelper helper, Block block, BlockPos pos) {
        check(helper, helper.getBlockState(pos).is(block), "expected " + block + " at " + pos + ", found " + helper.getBlockState(pos));
    }

    private static void check(GameTestHelper helper, boolean ok, String message) {
        if (!ok) {
            helper.fail(Component.literal(message), LANDING);
        }
    }
}
