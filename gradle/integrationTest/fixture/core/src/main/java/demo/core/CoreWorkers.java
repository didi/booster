package demo.core;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A plain JVM library on the app's classpath. */
public class CoreWorkers {

    public static ExecutorService pool() {
        return Executors.newCachedThreadPool();
    }

}
