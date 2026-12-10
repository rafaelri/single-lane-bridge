package bridge.sim;

import static bridge.sim.Road.*;
import static org.junit.jupiter.api.Assertions.*;

import bridge.TrafficController;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;
import org.junit.jupiter.api.Test;

class CarTest {

    private final Recording rec = new Recording();
    private final World world = new World(rec);

    private static void stepUntil(Car c, java.util.function.BooleanSupplier done) throws InterruptedException {
        for (int i = 0; i < 2000 && !done.getAsBoolean(); i++) c.step();
        assertTrue(done.getAsBoolean(), "condition never reached");
    }

    /** x of a RIGHT car whose front is 2 px before its stopping point. */
    private static final double RIGHT_BEFORE_STOP = SINGLE_LANE_START - STOP_MARGIN - CAR_LENGTH - 2;
    /** x of a LEFT car whose front is 2 px before its stopping point. */
    private static final double LEFT_BEFORE_STOP = SINGLE_LANE_END + STOP_MARGIN + 2;

    @Test
    void stoppingPointIsBeforeTheLanesMerge() {
        assertTrue(SINGLE_LANE_START - STOP_MARGIN < BRIDGE_START - RAMP);
        assertTrue(SINGLE_LANE_END + STOP_MARGIN > BRIDGE_END + RAMP);
    }

    @Test
    void carWaitingAtTheStopIsStillInItsOwnLane() throws Exception {
        Car r = new Car(1, Direction.RIGHT, RIGHT_BEFORE_STOP, rec, world);
        r.step();
        assertEquals(LANE_Y_RIGHT, Road.y(r.x() + CAR_LENGTH / 2.0, Direction.RIGHT));
        Car l = new Car(2, Direction.LEFT, LEFT_BEFORE_STOP, rec, world);
        l.step();
        assertEquals(LANE_Y_LEFT, Road.y(l.x() + CAR_LENGTH / 2.0, Direction.LEFT));
    }

    @Test
    void rightCarEntersOnceWhenFrontReachesBridge() throws Exception {
        Car c = new Car(1, Direction.RIGHT, RIGHT_BEFORE_STOP, rec, world);
        c.step();
        assertEquals(List.of("enterLeft"), rec.calls);
        for (int i = 0; i < 5; i++) c.step();
        assertEquals(List.of("enterLeft"), rec.calls);
        assertTrue(c.onBridge());
    }

    @Test
    void rightCarLeavesOnceWhenRearClears() throws Exception {
        Car c = new Car(1, Direction.RIGHT, RIGHT_BEFORE_STOP, rec, world);
        stepUntil(c, () -> c.x() >= SINGLE_LANE_END);
        for (int i = 0; i < 5; i++) c.step();
        assertEquals(List.of("enterLeft", "leaveRight"), rec.calls);
        assertFalse(c.onBridge());
    }

    @Test
    void leftCarMirrors() throws Exception {
        Car c = new Car(1, Direction.LEFT, LEFT_BEFORE_STOP, rec, world);
        c.step();
        assertEquals(List.of("enterRight"), rec.calls);
        stepUntil(c, () -> c.x() + CAR_LENGTH <= SINGLE_LANE_START);
        c.step();
        assertEquals(List.of("enterRight", "leaveLeft"), rec.calls);
    }

    @Test
    void keepsGapBehindStoppedCar() throws Exception {
        Car leader = world.spawn(Direction.RIGHT);
        Car follower = world.spawn(Direction.RIGHT);
        for (int i = 0; i < 200; i++) follower.step();
        double gap = leader.x() - (follower.x() + CAR_LENGTH);
        assertTrue(gap >= GAP, "gap " + gap);
        assertTrue(gap < GAP + STEP, "gap " + gap);
    }

    @Test
    void runtimeExceptionStopsCarAndReports() throws Exception {
        TrafficController boom = new Recording() {
            @Override public void enterLeft() { throw new IllegalStateException("boom"); }
        };
        World w = new World(boom);
        Car c = new Car(7, Direction.RIGHT, RIGHT_BEFORE_STOP, boom, w);
        w.add(c);
        PrintStream oldErr = System.err;
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        System.setErr(new PrintStream(err, true));
        try {
            Thread t = new Thread(c);
            t.start();
            t.join(5000);
            assertFalse(t.isAlive());
        } finally {
            System.setErr(oldErr);
        }
        assertTrue(err.toString().contains("Car stopped: controller threw java.lang.IllegalStateException: boom"), err.toString());
        assertTrue(w.snapshot().isEmpty());
    }

    @Test
    void stepReturnsFalseWhenOffCanvas() throws Exception {
        assertFalse(new Car(1, Direction.RIGHT, WIDTH - 1, rec, world).step());
        assertFalse(new Car(2, Direction.LEFT, -CAR_LENGTH + 1, rec, world).step());
        assertTrue(new Car(3, Direction.RIGHT, 10, rec, world).step());
    }
}
