package android.content;

import android.annotation.SuppressLint;
import android.os.Build;
import android.os.Bundle;
import android.os.IInterface;
import android.os.RemoteException;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

@SuppressLint("ObsoleteSdkInt")
public interface IContentProvider extends IInterface {

    @RequiresApi(Build.VERSION_CODES.Q)
    Bundle call(String callingPkg, String authority, String method, @Nullable String arg, @Nullable Bundle extras)
            throws RemoteException;

    @RequiresApi(Build.VERSION_CODES.R)
    Bundle call(String callingPkg, String featureId, String authority, String method, @Nullable String arg, @Nullable Bundle extras)
            throws RemoteException;

    @RequiresApi(Build.VERSION_CODES.S)
    Bundle call(AttributionSource attributionSource, String authority, String method, @Nullable String arg, @Nullable Bundle extras)
            throws RemoteException;
}
