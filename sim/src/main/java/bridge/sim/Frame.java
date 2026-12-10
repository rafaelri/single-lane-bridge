package bridge.sim;

import java.util.List;

/** Encodes a snapshot as "id,R|L,x,y,0|1" joined by ';'. */
public final class Frame {
    private Frame() {}

    public static String encode(List<World.CarState> cars) {
        StringBuilder sb = new StringBuilder();
        for (World.CarState c : cars) {
            if (sb.length() > 0) sb.append(';');
            sb.append(c.id()).append(',')
              .append(c.d() == Direction.RIGHT ? 'R' : 'L').append(',')
              .append(c.x()).append(',')
              .append(c.y()).append(',')
              .append(c.crashed() ? '1' : '0');
        }
        return sb.toString();
    }
}
