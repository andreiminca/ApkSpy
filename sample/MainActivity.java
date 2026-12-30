package dev.apkjadx.sample;

public class MainActivity extends android.app.Activity {
    public String message() { return "Before edit"; }
    public String message(int n) { return "Other overload"; }
    @Override public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        android.widget.TextView label = new android.widget.TextView(this);
        label.setText(message());
        setContentView(label);
    }
}
