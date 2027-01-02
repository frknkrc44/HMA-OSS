package android.os;

import androidx.annotation.NonNull;

public interface IUserManager extends IInterface {

    @NonNull int[] getProfileIds(int userId, boolean enabledOnly)
            throws RemoteException;

    boolean isSameProfileGroup(int userId, int otherUserId)
            throws RemoteException;
}
