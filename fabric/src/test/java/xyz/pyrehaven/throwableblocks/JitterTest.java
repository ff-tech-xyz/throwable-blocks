package xyz.pyrehaven.throwableblocks;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The tiny random variation on bounces, slides and hops: always small, never adds energy. */
final class JitterTest {
    private static final double PIXEL = 1.0 / 16.0;

    @Test
    void kickStaysWithinOnePixelAndVaries() {
        RandomSource rng = RandomSource.create(42L);
        Set<Double> distinct = new HashSet<>();
        boolean negative = false;
        boolean positive = false;
        for (int i = 0; i < 1000; i++) {
            Jitter.Flat kick = Jitter.kick(rng, Jitter.JITTER);
            for (double axis : new double[] {kick.x(), kick.z()}) {
                assertTrue(axis >= -PIXEL && axis <= PIXEL, "kick " + axis);
                distinct.add(axis);
                negative |= axis < 0;
                positive |= axis > 0;
            }
        }
        assertTrue(distinct.size() >= 50, "only " + distinct.size() + " distinct kicks");
        assertTrue(negative && positive, "both directions must appear");
    }

    @Test
    void sameSeedGivesTheSameKicks() {
        RandomSource a = RandomSource.create(7L);
        RandomSource b = RandomSource.create(7L);
        for (int i = 0; i < 100; i++) {
            assertEquals(Jitter.kick(a, Jitter.JITTER), Jitter.kick(b, Jitter.JITTER));
        }
    }

    @Test
    void zeroAmountGivesNoKick() {
        Jitter.Flat kick = Jitter.kick(RandomSource.create(1L), 0.0);
        assertEquals(0.0, kick.x());
        assertEquals(0.0, kick.z());
    }

    @Test
    void rotateKeepsLengthAndTurnsAtMostOnePixelPerBlock() {
        RandomSource rng = RandomSource.create(99L);
        double maxAngle = Math.atan(PIXEL);
        Set<Jitter.Flat> results = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            double x = 0.3 * Math.cos(i);
            double z = 0.3 * Math.sin(i * 1.7) + 0.01;
            Jitter.Flat out = Jitter.rotate(x, z, rng, Jitter.MAX_ANGLE);
            assertEquals(Math.hypot(x, z), Math.hypot(out.x(), out.z()), 1e-9);
            double turn = Math.abs(Math.atan2(x * out.z() - z * out.x(), x * out.x() + z * out.z()));
            assertTrue(turn <= maxAngle + 1e-9, "turned " + turn);
        }
        for (int i = 0; i < 20; i++) {
            results.add(Jitter.rotate(0.5, 0.0, rng, Jitter.MAX_ANGLE));
        }
        assertTrue(results.size() > 1, "rotation must vary between calls");
    }

    @Test
    void rotateLeavesZeroAtZero() {
        Jitter.Flat out = Jitter.rotate(0.0, 0.0, RandomSource.create(3L), Jitter.MAX_ANGLE);
        assertEquals(0.0, out.x());
        assertEquals(0.0, out.z());
    }

    @Test
    void onlyRealBouncesGetAKick() {
        RandomSource rng = RandomSource.create(5L);
        // A resting block: gravity's 0.04 a tick, even on slime, is cut to a full stop, so no kick.
        boolean tiny = Settle.bounceBack(-0.04, 0.95) != 0;
        assertSame(Jitter.Flat.ZERO, Jitter.bounceKick(tiny, rng));
        // Heavy blocks never bounce, so never get kicked.
        boolean heavy = Settle.bounceBack(-0.8, Settle.bounceShare(true, 0.8, 0.0)) != 0;
        assertSame(Jitter.Flat.ZERO, Jitter.bounceKick(heavy, rng));
        // A real bounce gets a fresh kick each time, within one pixel.
        boolean real = Settle.bounceBack(-0.8, 0.15) != 0;
        assertTrue(real);
        Set<Jitter.Flat> kicks = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            Jitter.Flat kick = Jitter.bounceKick(real, rng);
            assertTrue(Math.abs(kick.x()) <= PIXEL && Math.abs(kick.z()) <= PIXEL, "kick " + kick);
            kicks.add(kick);
        }
        assertTrue(kicks.size() > 40, "kicks must be re-rolled every bounce");
    }

    @Test
    void pickChoosesEveryTiedSpotSometimes() {
        RandomSource rng = RandomSource.create(11L);
        List<String> tied = List.of("north", "east", "south");
        Set<String> chosen = new HashSet<>();
        for (int i = 0; i < 300; i++) {
            String spot = Jitter.pick(tied, rng);
            assertTrue(tied.contains(spot));
            chosen.add(spot);
        }
        assertEquals(Set.copyOf(tied), chosen);
    }

    @Test
    void pickWithOneSpotAlwaysTakesIt() {
        RandomSource rng = RandomSource.create(12L);
        for (int i = 0; i < 50; i++) {
            assertEquals("only", Jitter.pick(List.of("only"), rng));
        }
    }

    @Test
    void pickWithNoSpotGivesNull() {
        assertNull(Jitter.pick(List.of(), RandomSource.create(13L)));
    }
}
