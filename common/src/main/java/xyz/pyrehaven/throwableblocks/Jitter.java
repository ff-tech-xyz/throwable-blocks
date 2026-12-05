package xyz.pyrehaven.throwableblocks;

import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * A tiny random variation for bounces and slides, so thrown blocks change direction a little each
 * time and piles spread out instead of locking up. About one pixel (1/16 block). Pure maths: the
 * random source is passed in (the block's own in game, a seeded one in tests).
 */
final class Jitter {
    /** One pixel: the most a bounce kick adds per axis, and the sideways drift per block travelled. */
    static final double JITTER = 1.0 / 16.0;
    /** The largest turn for a slide or hop: about 1/16 block sideways per block travelled. */
    static final double MAX_ANGLE = Math.atan(JITTER);

    /** A horizontal (x, z) vector. */
    record Flat(double x, double z) {
        static final Flat ZERO = new Flat(0.0, 0.0);
    }

    private Jitter() {}

    /** A horizontal offset with each axis uniform in [-amount, +amount]; exactly zero for amount 0. */
    static Flat kick(RandomSource rng, double amount) {
        if (amount <= 0.0) {
            return Flat.ZERO;
        }
        return new Flat(spread(rng, amount), spread(rng, amount));
    }

    /**
     * The kick for this tick's bounce: a fresh one after a real bounce, none when there was no
     * bounce or it was cut to a full stop, so a resting block is never pushed again.
     */
    static Flat bounceKick(boolean bounced, RandomSource rng) {
        return bounced ? kick(rng, JITTER) : Flat.ZERO;
    }

    /** Turns (x, z) by a uniform random angle in [-maxAngle, +maxAngle], keeping its length exactly. */
    static Flat rotate(double x, double z, RandomSource rng, double maxAngle) {
        if (x == 0.0 && z == 0.0) {
            return new Flat(x, z);
        }
        double angle = spread(rng, maxAngle);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Flat(x * cos - z * sin, x * sin + z * cos);
    }

    /** One of the equally good choices, picked at random; null if there are none. */
    static <T> T pick(List<T> tied, RandomSource rng) {
        return tied.isEmpty() ? null : tied.get(rng.nextInt(tied.size()));
    }

    private static double spread(RandomSource rng, double amount) {
        return (rng.nextDouble() * 2.0 - 1.0) * amount;
    }
}
