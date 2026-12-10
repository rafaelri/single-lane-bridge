package bridge.sim;

import bridge.DefaultTrafficController;

/** Entry point inside the simulation worker. */
public final class Main {

    private static final int FRAME_MS = 40;
    private static final int COMMAND_MS = 50;

    private Main() {}

    public static void main(String[] args) {
        World world = new World(new DefaultTrafficController());

        Thread frames = new Thread(() -> {
            try {
                while (true) {
                    Web.postFrame(Frame.encode(world.snapshot()));
                    Thread.sleep(FRAME_MS);
                }
            } catch (InterruptedException e) {
                // worker is going away
            }
        });
        frames.start();

        Thread commands = new Thread(() -> {
            try {
                while (true) {
                    String cmd = Web.pollCommand();
                    if ("R".equals(cmd)) {
                        new Thread(world.spawn(Direction.RIGHT)).start();
                    } else if ("L".equals(cmd)) {
                        new Thread(world.spawn(Direction.LEFT)).start();
                    } else {
                        Thread.sleep(COMMAND_MS);
                    }
                }
            } catch (InterruptedException e) {
                // worker is going away
            }
        });
        commands.start();
    }
}
