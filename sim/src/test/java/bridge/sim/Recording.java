package bridge.sim;

import bridge.TrafficController;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Controller that never blocks and records the calls it receives. */
class Recording implements TrafficController {
    final List<String> calls = Collections.synchronizedList(new ArrayList<>());
    public void enterLeft() { calls.add("enterLeft"); }
    public void leaveRight() { calls.add("leaveRight"); }
    public void enterRight() { calls.add("enterRight"); }
    public void leaveLeft() { calls.add("leaveLeft"); }
}
