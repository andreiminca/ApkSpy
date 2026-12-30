package dev.apkjadx.sample;
import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@interface Marker { String value(); }

public class Edges {
    public static Runnable worker() {
        return new Runnable() {
            public void run() { android.util.Log.i("fixture", "original"); }
        };
    }
    private int count;
    @Marker("method")
    public String format(@Marker("input") String value, long offset) {
        return value + offset + count;
    }
}
