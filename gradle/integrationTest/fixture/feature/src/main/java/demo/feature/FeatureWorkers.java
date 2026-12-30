package demo.feature;

/** Code delivered in the dynamic feature split. */
public class FeatureWorkers {

    public static Thread thread(Runnable task) {
        return new Thread(task);
    }

    public static int label() {
        return R.string.feature_label;
    }

    public static int baseTitle() {
        return demo.app.R.string.app_title;
    }

}
