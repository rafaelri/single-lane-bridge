package bridge;

/**
 * Called by every car around the single-lane bridge.
 * Red cars drive right: enterLeft() at the bridge, leaveRight() after crossing.
 * Blue cars drive left: enterRight() at the bridge, leaveLeft() after crossing.
 */
public interface TrafficController {

    void enterLeft() throws InterruptedException;

    void leaveRight() throws InterruptedException;

    void enterRight() throws InterruptedException;

    void leaveLeft() throws InterruptedException;
}
