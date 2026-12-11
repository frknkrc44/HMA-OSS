package org.frknkrc44.hma_oss.zygote.util.psp_wrappers;

import java.lang.reflect.InvocationTargetException;

public abstract class BaseWrapper {
    public abstract int[] getGids();

    public abstract boolean getIsTopApp();

    public abstract String getPackageName();

    public abstract int getTargetSdkVersion();

    public abstract int getZygotePolicyFlags();

    public abstract Builder newBuilder() throws NoSuchMethodException, InvocationTargetException, IllegalAccessException, InstantiationException;

    public static abstract class Builder {
        public abstract Builder setGids(int[] r1);

        public abstract Builder setBindMountAppsData(boolean z);

        public abstract Builder setZygotePolicyFlags(int r1);

        public abstract Object build();
    }
}
