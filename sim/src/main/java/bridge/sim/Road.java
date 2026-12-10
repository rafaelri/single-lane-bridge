package bridge.sim;

/** Geometry of the road, in canvas pixels. */
public final class Road {
    public static final int WIDTH = 960;
    public static final int HEIGHT = 320;
    public static final int BRIDGE_START = 400;
    public static final int BRIDGE_END = 560;
    public static final int CAR_LENGTH = 44;
    public static final int GAP = 14;
    public static final int STEP = 3;
    public static final int TICK_MS = 30;
    public static final int LANE_Y_RIGHT = 196;
    public static final int LANE_Y_LEFT = 124;
    public static final int BRIDGE_Y = 160;
    public static final int RAMP = 70;
    /** Where the two lanes merge into one (start of the left ramp) and split again (end of the right ramp). */
    public static final int SINGLE_LANE_START = BRIDGE_START - RAMP;
    public static final int SINGLE_LANE_END = BRIDGE_END + RAMP;
    /** Cars ask to enter this far before the merge, so a waiting car stays clear of oncoming traffic. */
    public static final int STOP_MARGIN = 10;

    private Road() {}

    /** Lane y at horizontal position x, blended onto the bridge over RAMP pixels on each side. */
    public static int y(double x, Direction d) {
        int lane = d == Direction.RIGHT ? LANE_Y_RIGHT : LANE_Y_LEFT;
        double t;
        if (x >= BRIDGE_START && x <= BRIDGE_END) {
            t = 1;
        } else if (x < BRIDGE_START) {
            t = Math.max(0, (x - (BRIDGE_START - RAMP)) / RAMP);
        } else {
            t = Math.max(0, ((BRIDGE_END + RAMP) - x) / RAMP);
        }
        return (int) Math.round(lane + (BRIDGE_Y - lane) * t);
    }
}
