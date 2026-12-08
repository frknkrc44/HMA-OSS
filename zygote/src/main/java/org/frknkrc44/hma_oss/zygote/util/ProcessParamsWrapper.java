package org.frknkrc44.hma_oss.zygote.util;

import org.frknkrc44.hma_oss.zygote.util.psp_wrappers.Android17Q3Wrapper;
import org.frknkrc44.hma_oss.zygote.util.psp_wrappers.Android18Wrapper;
import org.frknkrc44.hma_oss.zygote.util.psp_wrappers.BaseWrapper;

/**
 * Google added ProcessParams as a replacement for params of
 * the ZygoteProcess.start() in Android 17 QPR3 Beta 1,
 * but renamed it to ProcessStartParams in Android 18.
 * </br></br>
 * This class is created to keep the similar code while
 * proxying the methods to the old/new type of instances.
 */
public abstract class ProcessParamsWrapper {
    private static final boolean useNewClass;

    static {
        boolean isNewClass;
        try {
            Class.forName("android.os.ProcessParams");
            isNewClass = false;
        } catch (Throwable ignored) {
            isNewClass = true;
        }

        useNewClass = isNewClass;
    }

    public static BaseWrapper wrap(Object processParamsObj) {
        return useNewClass
                ? new Android18Wrapper(processParamsObj)
                : new Android17Q3Wrapper(processParamsObj);
    }
}
