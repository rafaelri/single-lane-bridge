package bridge;

/*
 * Single-lane bridge.
 *
 * Red cars drive to the right: they call enterLeft() when they reach the
 * bridge and leaveRight() when they have crossed it.
 * Blue cars drive to the left: enterRight() ... leaveLeft().
 * Never let cars from both sides be on the bridge at the same time.
 *
 * Allowed: primitive types, arrays, String, fields, synchronized,
 * wait(), notify() and notifyAll(). Nothing from java.util.concurrent,
 * no other libraries, no lambdas, no new threads.
 * Don't busy-wait: block with wait() inside a while loop.
 * System.out.println output appears in the panel below.
 */
public class DefaultTrafficController implements TrafficController {

    public void enterLeft() throws InterruptedException {
    }

    public void leaveRight() throws InterruptedException {
    }

    public void enterRight() throws InterruptedException {
    }

    public void leaveLeft() throws InterruptedException {
    }
}
