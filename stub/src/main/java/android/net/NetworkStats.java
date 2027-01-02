package android.net;

import android.os.Build;

import androidx.annotation.DeprecatedSinceApi;
import androidx.annotation.RequiresApi;

public class NetworkStats {
    public NetworkStats(long elapsedRealtime, int initialSize) {
        throw new RuntimeException("STUB");
    }

    public static class Entry {
        public int uid;
    }

    public int size() {
        throw new RuntimeException("STUB");
    }

    public Entry getValues(int i, Entry recycle) {
        throw new RuntimeException("STUB");
    }

    public long getElapsedRealtime() {
        throw new RuntimeException("STUB");
    }

    @DeprecatedSinceApi(api = Build.VERSION_CODES.R)
    public NetworkStats addValues(Entry entry) {
        throw new RuntimeException("STUB");
    }

    @RequiresApi(Build.VERSION_CODES.R)
    public NetworkStats insertEntry(Entry entry) {
        throw new RuntimeException("STUB");
    }
}
