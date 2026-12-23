package me.redlez.dragonruntime;

/** Optional callbacks. Implementations are called from worker threads; marshal to the UI thread if needed. */
public interface RuntimeListener {
    default void onTaskStarted(String task, long totalBytes) { }
    default void onProgress(String task, long completedBytes, long totalBytes) { }
    default void onTaskCompleted(String task) { }
    default void onLog(String message) { }
    default void onError(String task, Throwable error) { }
    default void onGameOutput(String line) { }
    default void onGameStarted(Process process) { }
    default void onGameStopped(int exitCode) { }
}
