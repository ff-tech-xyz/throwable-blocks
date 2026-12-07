package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import xyz.pyrehaven.throwableblocks.mixin.FallingBlockEntityInvoker;

/**
 * Turns a thrown block to its flight: before it is spawned (so the spawn packet, the display and
 * the block it lands as all have it), then every tick to its velocity ({@link #keepTurned}), so it
 * lands the way it was last moving. Works from the block's own properties, so modded blocks turn
 * too, and only ever sets a value the property allows:
 * <ul>
 *   <li>{@code axis} (logs, pillars, chains, rods; nether portal's horizontal-only axis): the axis the
 *   flight mostly moves along, or the next best one the block allows.</li>
 *   <li>any direction property (pistons, observers, end rods; furnaces and anvils horizontal-only;
 *   hoppers without up; spikes' up/down {@code vertical_direction}): the allowed direction closest
 *   to the flight.</li>
 * </ul>
 * {@link #pointable}, {@link #base} and {@link #pointing} tell the display what to rotate.
 * Any other property, waterlogged included, is left as it is. A tie keeps the current value.
 */
public final class Orient {
    private static final String AXIS = "axis";
    /** Below this a flight has no direction to turn to; also how close two scores count as a tie. */
    private static final double EPSILON = 1.0E-9;
    /** Slower than this (blocks per tick) a block has no heading: it keeps the way it was turned. */
    static final double STILL_SPEED = 0.01;

    private Orient() {}

    /** The state turned to fly along {@code flight} (any length); the same instance if nothing changes. */
    public static BlockState toFlight(BlockState state, Vec3 flight) {
        double length = Math.sqrt(flight.x * flight.x + flight.y * flight.y + flight.z * flight.z);
        if (length < EPSILON) {
            return state;
        }
        double x = flight.x / length;
        double y = flight.y / length;
        double z = flight.z / length;
        BlockState turned = state;
        for (Property<?> property : turned.getProperties()) {
            if (property.getValueClass() == Direction.class) {
                turned = facing(turned, cast(property), x, y, z);
            } else if (property.getValueClass() == Direction.Axis.class && property.getName().equals(AXIS)) {
                turned = axis(turned, cast(property), x, y, z);
            }
        }
        return turned;
    }

    /**
     * Called every tick of a thrown falling block right after it moved: the block it lands as is
     * kept turned to the way it is moving, so it lands the way it was last going. Left as it is
     * while it is nearly still or settle-sliding to a spot (that slide never turns it).
     */
    public static void keepTurned(FallingBlockEntity block, ThrownState state) {
        Vec3 velocity = block.getDeltaMovement();
        if (state.settling() || velocity.length() < STILL_SPEED) {
            return;
        }
        BlockState now = block.getBlockState();
        BlockState turned = toFlight(now, velocity);
        if (turned != now) {
            ((FallingBlockEntityInvoker) block).throwableBlocks$setBlockState(turned);
        }
    }

    /** The state with every direction pointing up and every axis vertical, where the block allows it: the pose a display is rotated from. */
    public static BlockState base(BlockState state) {
        BlockState based = state;
        for (Property<?> property : state.getProperties()) {
            if (property.getValueClass() == Direction.class && property.getPossibleValues().contains(Direction.UP)) {
                based = with(based, Orient.<Direction>cast(property), Direction.UP);
            } else if (property.getValueClass() == Direction.Axis.class && property.getName().equals(AXIS)
                    && property.getPossibleValues().contains(Direction.Axis.Y)) {
                based = with(based, Orient.<Direction.Axis>cast(property), Direction.Axis.Y);
            }
        }
        return based;
    }

    /** The way this state points (its first direction property, or the positive end of its axis); null if it has neither. */
    @Nullable
    public static Direction pointing(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property.getValueClass() == Direction.class) {
                return (Direction) state.getValue(property);
            } else if (property.getValueClass() == Direction.Axis.class && property.getName().equals(AXIS)) {
                return Direction.fromAxisAndDirection((Direction.Axis) state.getValue(property), Direction.AxisDirection.POSITIVE);
            }
        }
        return null;
    }

    /** Whether the block has a direction or axis to turn: anything {@link #toFlight} can change. */
    public static boolean pointable(BlockState state) {
        return pointing(state) != null;
    }

    /** The allowed direction with the largest dot product with the flight (x, y, z is a unit vector). */
    private static BlockState facing(BlockState state, Property<Direction> property, double x, double y, double z) {
        Direction best = state.getValue(property);
        double bestScore = dot(best, x, y, z);
        for (Direction direction : property.getPossibleValues()) {
            double score = dot(direction, x, y, z);
            if (score > bestScore + EPSILON) {
                best = direction;
                bestScore = score;
            }
        }
        return with(state, property, best);
    }

    /** The allowed axis along which the flight moves most (x, y, z is a unit vector). */
    private static BlockState axis(BlockState state, Property<Direction.Axis> property, double x, double y, double z) {
        Direction.Axis best = state.getValue(property);
        double bestScore = Math.abs(best.choose(x, y, z));
        for (Direction.Axis axis : property.getPossibleValues()) {
            double score = Math.abs(axis.choose(x, y, z));
            if (score > bestScore + EPSILON) {
                best = axis;
                bestScore = score;
            }
        }
        return with(state, property, best);
    }

    private static double dot(Direction direction, double x, double y, double z) {
        return direction.getStepX() * x + direction.getStepY() * y + direction.getStepZ() * z;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, T value) {
        return state.getValue(property).equals(value) ? state : state.setValue(property, value);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> Property<T> cast(Property<?> property) {
        return (Property<T>) property;
    }
}
