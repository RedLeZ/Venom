package me.redlez.dragonruntime;

import java.io.IOException;

/** Handle returned immediately after the game process is started. */
public final class GameProcess {
    private final Process process;
    public GameProcess(Process process) { this.process = process; }
    public Process process() { return process; }
    public boolean isAlive() { return process.isAlive(); }
    public int waitFor() throws InterruptedException { return process.waitFor(); }
    public void destroy() { process.destroy(); }
    public void destroyForcibly() { process.destroyForcibly(); }
    public boolean waitFor(long timeout, java.util.concurrent.TimeUnit unit) throws InterruptedException {
        return process.waitFor(timeout, unit);
    }
}
