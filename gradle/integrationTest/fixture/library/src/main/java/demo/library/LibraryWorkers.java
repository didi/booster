package demo.library;

/** An Android library that does not apply Booster: the app transforms its classes. */
public class LibraryWorkers {

    public static Thread thread(Runnable task) {
        return new Thread(task);
    }

    public static int name() {
        return R.string.library_name;
    }

}
