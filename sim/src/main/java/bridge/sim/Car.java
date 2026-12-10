package bridge.sim;

import static bridge.sim.Road.*;

import bridge.TrafficController;

/** One car. x is its left edge. "On the bridge" means the whole single-lane stretch, ramps included. Runs on its own thread; all controller calls happen here. */
public class Car implements Runnable {

    private final int id;
    private final Direction direction;
    private final TrafficController controller;
    private final World world;
    private volatile double x;
    private volatile boolean entered;
    private volatile boolean left;

    public Car(int id, Direction direction, double x, TrafficController controller, World world) {
        this.id = id;
        this.direction = direction;
        this.x = x;
        this.controller = controller;
        this.world = world;
    }

    /** Advances one tick. Returns false once the car is completely off the canvas. */
    public boolean step() throws InterruptedException {
        if (roomToMove()) {
            x += direction == Direction.RIGHT ? STEP : -STEP;
        }
        if (direction == Direction.RIGHT) {
            if (!entered && x + CAR_LENGTH >= SINGLE_LANE_START - STOP_MARGIN) {
                controller.enterLeft();
                entered = true;
            }
            if (entered && !left && x >= SINGLE_LANE_END) {
                controller.leaveRight();
                left = true;
            }
            return x < WIDTH;
        } else {
            if (!entered && x <= SINGLE_LANE_END + STOP_MARGIN) {
                controller.enterRight();
                entered = true;
            }
            if (entered && !left && x + CAR_LENGTH <= SINGLE_LANE_START) {
                controller.leaveLeft();
                left = true;
            }
            return x + CAR_LENGTH > 0;
        }
    }

    private boolean roomToMove() {
        Car ahead = world.ahead(this);
        if (ahead == null) return true;
        double gap = direction == Direction.RIGHT
                ? ahead.x() - (x + CAR_LENGTH)
                : x - (ahead.x() + CAR_LENGTH);
        return gap - STEP >= GAP;
    }

    @Override
    public void run() {
        try {
            while (step()) {
                Thread.sleep(TICK_MS);
            }
        } catch (InterruptedException e) {
            // simulation stopped
        } catch (RuntimeException e) {
            System.err.println("Car stopped: controller threw " + e);
        } finally {
            world.remove(this);
        }
    }

    public int id() { return id; }
    public Direction direction() { return direction; }
    public double x() { return x; }
    public boolean onBridge() { return entered && !left; }
}
