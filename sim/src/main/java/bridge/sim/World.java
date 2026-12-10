package bridge.sim;

import static bridge.sim.Road.*;

import bridge.TrafficController;
import java.util.ArrayList;
import java.util.List;

/** All cars currently on the road. Thread-safe. */
public class World {

    public record CarState(int id, Direction d, int x, int y, boolean crashed) {}

    private final TrafficController controller;
    private final List<Car> cars = new ArrayList<>();
    private int nextId = 1;

    public World(TrafficController controller) {
        this.controller = controller;
    }

    /** Creates a car at its edge (behind any queued car of the same direction). Does not start it. */
    public synchronized Car spawn(Direction d) {
        Car last = last(d);
        double x;
        if (d == Direction.RIGHT) {
            x = last == null ? -CAR_LENGTH : Math.min(-CAR_LENGTH, last.x() - CAR_LENGTH - GAP);
        } else {
            x = last == null ? WIDTH : Math.max(WIDTH, last.x() + CAR_LENGTH + GAP);
        }
        Car c = new Car(nextId++, d, x, controller, this);
        cars.add(c);
        return c;
    }

    synchronized void add(Car c) {
        cars.add(c);
    }

    public synchronized void remove(Car c) {
        cars.remove(c);
    }

    /** Nearest car in front of c, same direction; null if none. */
    public synchronized Car ahead(Car c) {
        Car best = null;
        for (Car o : cars) {
            if (o == c || o.direction() != c.direction()) continue;
            boolean inFront = c.direction() == Direction.RIGHT ? o.x() > c.x() : o.x() < c.x();
            if (!inFront) continue;
            if (best == null || Math.abs(o.x() - c.x()) < Math.abs(best.x() - c.x())) best = o;
        }
        return best;
    }

    /** The car furthest back in direction d (the most recently queued). */
    private Car last(Direction d) {
        Car last = null;
        for (Car o : cars) {
            if (o.direction() != d) continue;
            if (last == null || (d == Direction.RIGHT ? o.x() < last.x() : o.x() > last.x())) last = o;
        }
        return last;
    }

    public synchronized List<CarState> snapshot() {
        boolean rightOn = false;
        boolean leftOn = false;
        for (Car c : cars) {
            if (!c.onBridge()) continue;
            if (c.direction() == Direction.RIGHT) rightOn = true; else leftOn = true;
        }
        boolean crash = rightOn && leftOn;
        List<CarState> states = new ArrayList<>();
        for (Car c : cars) {
            int x = (int) Math.round(c.x());
            states.add(new CarState(c.id(), c.direction(), x,
                    Road.y(c.x() + CAR_LENGTH / 2.0, c.direction()), crash && c.onBridge()));
        }
        return states;
    }
}
