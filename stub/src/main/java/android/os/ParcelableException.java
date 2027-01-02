package android.os;

import androidx.annotation.NonNull;

public final class ParcelableException extends RuntimeException implements Parcelable {
    public ParcelableException(Throwable t) {
        super(t);
    }

    public static final Creator<ParcelableException> CREATOR = new Creator<>() {
        @Override
        public ParcelableException createFromParcel(Parcel in) {
            throw new RuntimeException("STUB");
        }

        @Override
        public ParcelableException[] newArray(int size) {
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
