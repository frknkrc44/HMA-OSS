package android.net;

import android.os.Parcel;
import android.os.Parcelable;

import androidx.annotation.NonNull;

public final class NetworkStatsHistory implements Parcelable {
    public NetworkStatsHistory(long bucketDuration, int initialSize, int fields) {
        throw new RuntimeException("STUB");
    }

    public static final Creator<NetworkStatsHistory> CREATOR = new Creator<>() {
        @Override
        public NetworkStatsHistory createFromParcel(Parcel in) {
            throw new RuntimeException("STUB");
        }

        @Override
        public NetworkStatsHistory[] newArray(int size) {
            throw new RuntimeException("STUB");
        }
    };

    @Override
    public int describeContents() {
        throw new RuntimeException("STUB");
    }

    @Override
    public void writeToParcel(@NonNull Parcel parcel, int i) {
        throw new RuntimeException("STUB");
    }
}
