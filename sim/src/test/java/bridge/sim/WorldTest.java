package bridge.sim;

import static bridge.sim.Road.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class WorldTest {

    private final Recording rec = new Recording();
    private final World world = new World(rec);

    private static void driveOntoBridge(Car c) throws InterruptedException {
        for (int i = 0; i < 2000 && !c.onBridge(); i++) c.step();
        assertTrue(c.onBridge());
    }

    @Test
    void secondSpawnQueuesBehindFirst() {
        Car first = world.spawn(Direction.RIGHT);
        Car second = world.spawn(Direction.RIGHT);
        assertEquals(first.x() - CAR_LENGTH - GAP, second.x(), 0.001);
        Car l1 = world.spawn(Direction.LEFT);
        Car l2 = world.spawn(Direction.LEFT);
        assertEquals(l1.x() + CAR_LENGTH + GAP, l2.x(), 0.001);
    }

    @Test
    void snapshotFlagsCrashWhenBothDirectionsOnBridge() throws Exception {
        Car r = new Car(1, Direction.RIGHT, SINGLE_LANE_START - STOP_MARGIN - CAR_LENGTH - 2, rec, world);
        Car l = new Car(2, Direction.LEFT, SINGLE_LANE_END + STOP_MARGIN + 2, rec, world);
        world.add(r);
        world.add(l);
        driveOntoBridge(r);
        driveOntoBridge(l);
        List<World.CarState> s = world.snapshot();
        assertEquals(2, s.size());
        assertTrue(s.stream().allMatch(World.CarState::crashed));
    }

    @Test
    void noCrashWithOneDirection() throws Exception {
        Car r = new Car(1, Direction.RIGHT, SINGLE_LANE_START - STOP_MARGIN - CAR_LENGTH - 2, rec, world);
        world.add(r);
        driveOntoBridge(r);
        assertFalse(world.snapshot().get(0).crashed());
    }

    @Test
    void yBlendsOntoBridge() {
        assertEquals(BRIDGE_Y, Road.y(BRIDGE_START, Direction.RIGHT));
        assertEquals(LANE_Y_RIGHT, Road.y(0, Direction.RIGHT));
        assertEquals(LANE_Y_LEFT, Road.y(0, Direction.LEFT));
        assertEquals(LANE_Y_LEFT, Road.y(WIDTH, Direction.LEFT));
    }
}
