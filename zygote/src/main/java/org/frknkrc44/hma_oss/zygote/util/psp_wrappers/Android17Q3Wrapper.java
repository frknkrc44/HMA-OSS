package org.frknkrc44.hma_oss.zygote.util.psp_wrappers;

import android.os.ProcessParams;

import com.v7878.unsafe.ArtMethodUtils;

import java.lang.reflect.InvocationTargetException;

public class Android17Q3Wrapper extends BaseWrapper {
    private final ProcessParams processParamsObj;

    public Android17Q3Wrapper(Object processParamsObj) {
        this.processParamsObj = (ProcessParams) processParamsObj;
    }

    @Override
    public int[] getGids() {
        return processParamsObj.gids;
    }

    @Override
    public boolean getIsTopApp() {
        return processParamsObj.isTopApp;
    }

    @Override
    public String getPackageName() {
        return processParamsObj.packageName;
    }

    @Override
    public int getTargetSdkVersion() {
        return processParamsObj.targetSdkVersion;
    }

    @Override
    public int getZygotePolicyFlags() {
        return processParamsObj.zygotePolicyFlags;
    }

    @SuppressWarnings("JavaReflectionMemberAccess")
    @Override
    public BaseWrapper.Builder newBuilder() throws NoSuchMethodException, InvocationTargetException, IllegalAccessException, InstantiationException {
        var constructor = ProcessParams.Builder.class
                .getDeclaredConstructor(ProcessParams.class);
        ArtMethodUtils.makeExecutablePublic(constructor);
        return new Builder(constructor.newInstance(processParamsObj));
    }

   private static class Builder extends BaseWrapper.Builder {
        private final ProcessParams.Builder builder;

        private Builder(ProcessParams.Builder builder) {
            this.builder = builder;
        }

        @Override
        public BaseWrapper.Builder setGids(int[] r1) {
            builder.setGids(r1);
            return this;
        }

        @Override
        public BaseWrapper.Builder setBindMountAppsData(boolean z) {
            builder.setBindMountAppsData(z);
            return this;
        }

        @Override
        public BaseWrapper.Builder setZygotePolicyFlags(int r1) {
            builder.setZygotePolicyFlags(r1);
            return this;
        }

        @Override
        public Object build() {
            return builder.build();
        }
    }
}
