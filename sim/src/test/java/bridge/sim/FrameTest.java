package bridge.sim;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class FrameTest {

    @Test
    void encodesCars() {
        assertEquals("1,R,10,196,0;2,L,600,124,1", Frame.encode(List.of(
                new World.CarState(1, Direction.RIGHT, 10, 196, false),
                new World.CarState(2, Direction.LEFT, 600, 124, true))));
        assertEquals("", Frame.encode(List.of()));
    }
}
