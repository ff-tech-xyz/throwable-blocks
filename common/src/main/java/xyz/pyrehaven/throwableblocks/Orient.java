package xyz.pyrehaven.throwableblocks;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;

/**
 * Turns a thrown block to its flight, once, before it is spawned (so the spawn packet, the display
 * and the block it lands as all have it). Works from the block's own properties, so modded blocks
 * turn too, and only ever sets a value the property allows:
 * <ul>
 *   <li>{@code vertical_direction} (spikes like pointed dripstone): down, and {@code thickness} a tip.</li>
 *   <li>{@code axis} (logs, pillars, chains, rods; nether portal's horizontal-only axis): the axis the
 *   flight mostly moves along, or the next best one the block allows.</li>
 *   <li>{@code facing} (pistons, observers, dispensers; furnaces and anvils horizontal-only; hoppers
 *   without up): the allowed direction closest to the flight.</li>
 * </ul>
 * Any other property, waterlogged included, is left as it is. A tie keeps the current value.
 */
public final class Orient {
    private static final String VERTICAL = "vertical_direction";
    private static final String FACING = "facing";
    private static final String AXIS = "axis";
    /** Below this a flight has no direction to turn to; also how close two scores count as a tie. */
    private static final double EPSILON = 1.0E-9;

    private Orient() {}

    /** The state turned to fly along {@code flight} (any length); the same instance if nothing changes. */
    public static BlockState toFlight(BlockState state, Vec3 flight) {
        BlockState turned = pointDown(state);
        double length = Math.sqrt(flight.x * flight.x + flight.y * flight.y + flight.z * flight.z);
        if (length < EPSILON) {
            return turned;
        }
        double x = flight.x / length;
        double y = flight.y / length;
        double z = flight.z / length;
        for (Property<?> property : turned.getProperties()) {
            if (property.getValueClass() == Direction.class && property.getName().equals(FACING)) {
                turned = facing(turned, cast(property), x, y, z);
            } else if (property.getValueClass() == Direction.Axis.class && property.getName().equals(AXIS)) {
                turned = axis(turned, cast(property), x, y, z);
            }
        }
        return turned;
    }

    /**
     * A spike (any block with a {@code vertical_direction} that allows down) points down, a tip like
     * a falling stalactite. The thickness is set by its name ("thickness" = "tip"), because its
     * property class was renamed between supported versions. Anything else is returned as it is.
     */
    static BlockState pointDown(BlockState state) {
        Property<Direction> vertical = find(state, VERTICAL, Direction.class);
        if (vertical == null || !vertical.getPossibleValues().contains(Direction.DOWN)) {
            return state;
        }
        BlockState down = with(state, vertical, Direction.DOWN);
        return Thrower.withNamed(down, "thickness", "tip");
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
    private static <T extends Comparable<T>> Property<T> find(BlockState state, String name, Class<T> type) {
        Property<?> found = state.getBlock().getStateDefinition().getProperty(name);
        return found != null && found.getValueClass() == type ? (Property<T>) found : null;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> Property<T> cast(Property<?> property) {
        return (Property<T>) property;
    }
}
