package org.frknkrc44.hma_oss.zygote.util;

import android.os.ProcessParams;
import android.os.ProcessStartParams;

import com.v7878.unsafe.ArtMethodUtils;

import java.lang.reflect.InvocationTargetException;

/**
 * Google added ProcessParams as a replacement for params of
 * the ZygoteProcess.start() in Android 17 QPR3 Beta 1,
 * but renamed it to ProcessStartParams in Android 18.
 * </br></br>
 * This class is created to keep the similar code while
 * proxying the methods to the old/new type of instances.
 */
public final class ProcessParamsWrapper {
    private final Object processParamsObj;
    private static boolean isNewClass;

    static {
        try {
            Class.forName("android.os.ProcessParams");
            isNewClass = false;
        } catch (Throwable ignored) {
            isNewClass = true;
        }
    }

    public ProcessParamsWrapper(Object processParamsObj) {
        this.processParamsObj = processParamsObj;
    }

    public int[] getGids() {
        return isNewClass
                ? ((ProcessStartParams) processParamsObj).gids
                : ((ProcessParams) processParamsObj).gids;
    }

    public boolean getIsTopApp() {
        return isNewClass
                ? ((ProcessStartParams) processParamsObj).isTopApp
                : ((ProcessParams) processParamsObj).isTopApp;
    }

    public String getPackageName() {
        return isNewClass
                ? ((ProcessStartParams) processParamsObj).packageName
                : ((ProcessParams) processParamsObj).packageName;
    }

    public int getTargetSdkVersion() {
        return isNewClass
                ? ((ProcessStartParams) processParamsObj).targetSdkVersion
                : ((ProcessParams) processParamsObj).targetSdkVersion;
    }

    public int getZygotePolicyFlags() {
        return isNewClass
                ? ((ProcessStartParams) processParamsObj).zygotePolicyFlags
                : ((ProcessParams) processParamsObj).zygotePolicyFlags;
    }

    public Builder newBuilder() throws NoSuchMethodException, InvocationTargetException, IllegalAccessException, InstantiationException {
        if (isNewClass) {
            var constructor = ProcessStartParams.Builder.class
                    .getDeclaredConstructor(ProcessStartParams.class);
            ArtMethodUtils.makeExecutablePublic(constructor);
            return new Builder(constructor.newInstance(processParamsObj));
        }

        var constructor = ProcessParams.Builder.class
                .getDeclaredConstructor(ProcessParams.class);
        ArtMethodUtils.makeExecutablePublic(constructor);
        return new Builder(constructor.newInstance(processParamsObj));
    }

    public static final class Builder {
        private final Object processParamsBuilderObj;

        private Builder(Object processParamsBuilderObj) {
            this.processParamsBuilderObj = processParamsBuilderObj;
        }

        public Builder setGids(int[] r1) {
            if (isNewClass) {
                ((ProcessStartParams.Builder) processParamsBuilderObj).setGids(r1);
            } else {
                ((ProcessParams.Builder) processParamsBuilderObj).setGids(r1);
            }

            return this;
        }

        public Builder setBindMountAppsData(boolean z) {
            if (isNewClass) {
                ((ProcessStartParams.Builder) processParamsBuilderObj).setBindMountAppsData(z);
            } else {
                ((ProcessParams.Builder) processParamsBuilderObj).setBindMountAppsData(z);
            }

            return this;
        }

        public Builder setZygotePolicyFlags(int r1) {
            if (isNewClass) {
                ((ProcessStartParams.Builder) processParamsBuilderObj).setZygotePolicyFlags(r1);
            } else {
                ((ProcessParams.Builder) processParamsBuilderObj).setZygotePolicyFlags(r1);
            }

            return this;
        }

        public Object build() {
            return isNewClass
                    ? ((ProcessStartParams.Builder) processParamsBuilderObj).build()
                    : ((ProcessParams.Builder) processParamsBuilderObj).build();
        }
    }
}
