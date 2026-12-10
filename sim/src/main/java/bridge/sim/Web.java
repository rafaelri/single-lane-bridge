package bridge.sim;

import org.teavm.jso.JSBody;

/** The only place that talks to the browser (the simulation worker's global scope). */
final class Web {
    private Web() {}

    @JSBody(params = "frame", script = "self.postMessage({type: 'frame', data: frame});")
    static native void postFrame(String frame);

    /** Next queued command ("R" or "L"), or null. The worker pushes into self.__commands. */
    @JSBody(script = "return (self.__commands && self.__commands.length) ? self.__commands.shift() : null;")
    static native String pollCommand();
}
