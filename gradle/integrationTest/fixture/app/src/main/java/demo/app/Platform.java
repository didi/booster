package demo.app;

import android.content.Context;
import android.media.MediaPlayer;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

/** One method per platform API that a transformer redirects. */
public class Platform {

    public static void toast(Context context) {
        Toast.makeText(context, "hello", Toast.LENGTH_SHORT).show();
    }

    public static MediaPlayer player(Context context, Uri uri) {
        return MediaPlayer.create(context, uri);
    }

    public static void log() {
        Log.d("demo", "hello");
    }

}
