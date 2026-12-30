package demo.app;

import java.util.Timer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One method per construct that the thread transformer rewrites. */
public class Workers {

    public static Thread thread(Runnable task) {
        return new Thread(task);
    }

    public static Thread namedThread(Runnable task) {
        return new Thread(task, "demo-worker");
    }

    public static ExecutorService pool() {
        return Executors.newFixedThreadPool(2);
    }

    public static Timer timer() {
        return new Timer();
    }

}
