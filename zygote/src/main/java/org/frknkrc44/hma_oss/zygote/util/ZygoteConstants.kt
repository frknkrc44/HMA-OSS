package org.frknkrc44.hma_oss.zygote.util

object ZygoteConstants {
    const val SYSTEM_SERVER_CLASS = "com.android.server.SystemServer"
    const val ZYGOTE_INIT_CLASS = "com.android.internal.os.ZygoteInit"
    const val COMPUTER_ENGINE_CLASS = "com.android.server.pm.ComputerEngine"
    const val PACKAGE_MANAGER_SERVICE_CLASS = "com.android.server.pm.PackageManagerService"
    const val PMS_COMPUTER_TRACKER_CLASS = $$"com.android.server.pm.PackageManagerService$ComputerTracker"
    const val PMS_COMPUTER_ENGINE_CLASS = $$"com.android.server.pm.PackageManagerService$ComputerEngine"
    const val PMS_IPACKAGE_MANAGER_IMPL_CLASS = $$"com.android.server.pm.PackageManagerService$IPackageManagerImpl"
    const val APPS_FILTER_CLASS = "com.android.server.pm.AppsFilter"
    const val APPS_FILTER_IMPL_CLASS = "com.android.server.pm.AppsFilterImpl"
    const val STORAGE_MANAGER_SERVICE_CLASS = "com.android.server.StorageManagerService"
    const val STORAGE_MANAGER_SERVICE_LIFECYCLE_CLASS = $$"com.android.server.StorageManagerService$Lifecycle"
    const val ACCESSIBILITY_SERVICE_CLASS = "com.android.server.accessibility.AccessibilityManagerService"
    const val CONTENT_PROVIDER_TRANSPORT_CLASS = $$"android.content.ContentProvider$Transport"
    const val IMM_SERVICE_CLASS = "com.android.server.inputmethod.InputMethodManagerService"
    const val IMM_IMPL_CLASS = "com.android.server.inputmethod.IInputMethodManagerImpl"
    const val ACTIVITY_STARTER_CLASS = "com.android.server.wm.ActivityStarter"
    const val ZYGOTE_PROCESS_CLASS = "android.os.ZygoteProcess"
    const val NATIVE_ZYGOTE_PROCESS_CLASS = "android.os.NativeZygoteProcess"
    const val PROCESS_LIST_CLASS = "com.android.server.am.ProcessList"
    const val PROCESS_RECORD_INTERNAL_CLASS = "com.android.server.am.psc.ProcessRecordInternal"
    const val ACTIVITY_MANAGER_SERVICE_CLASS = "com.android.server.am.ActivityManagerService"
    const val BROADCAST_HELPER_CLASS = "com.android.server.pm.BroadcastHelper"
    const val PACKAGE_MONITOR_CLASS = "com.android.internal.content.PackageMonitor"
    const val SERVICE_RECORD_CLASS = "com.android.server.am.ServiceRecord"
    const val BROADCAST_QUEUE_CLASS = "com.android.server.am.BroadcastQueue"
    const val BROADCAST_QUEUE_IMPL_CLASS = "com.android.server.am.BroadcastQueueImpl"
    const val BROADCAST_PROCESS_QUEUE_CLASS = "com.android.server.am.BroadcastProcessQueue"
    const val BROADCAST_RECORD_CLASS = "com.android.server.am.BroadcastRecord"
    const val BROADCAST_STICKY_CACHE_CLASS = "android.app.BroadcastStickyCache"
    const val USAGE_STATS_BINDER_SERVICE_CLASS = $$"com.android.server.usage.UsageStatsService$BinderService"
    const val DEVICE_IDLE_CONTROLLER_BINDER_SERVICE_CLASS = $$"com.android.server.DeviceIdleController$BinderService"
    const val LAUNCHER_APPS_IMPL_CLASS = $$"com.android.server.pm.LauncherAppsService$LauncherAppsImpl"
    const val STORAGE_STATS_SERVICE_CLASS = "com.android.server.usage.StorageStatsService"
    const val NETWORK_STATS_COLLECTION_PRE_T_CLASS = "com.android.server.net.NetworkStatsCollection"
    const val NETWORK_STATS_COLLECTION_T_CLASS = "android.net.NetworkStatsCollection"
    const val PERMISSION_MANAGER_SERVICE_CLASS = "com.android.server.pm.permission.PermissionManagerService"
    const val PERMISSION_MANAGER_SERVICE_IMPL_CLASS =
        $$"com.android.server.pm.permission.PermissionManagerService$PermissionManagerServiceInternalImpl"
    const val DEVICE_POLICY_MANAGER_CLASS = "com.android.server.devicepolicy.DevicePolicyManagerService"
    const val DP_OWNERS_CLASS = "com.android.server.devicepolicy.Owners"
    const val ACCOUNT_MANAGER_SERVICE_CLASS = "com.android.server.accounts.AccountManagerService"
    const val SYNC_MANAGER_CLASS = "com.android.server.content.SyncManager"
    const val PACKAGE_INSTALLER_SERVICE_CLASS = "com.android.server.pm.PackageInstallerService"
    const val INSTALLER_CLASS = "com.android.server.pm.Installer"
    const val APP_WIDGET_SERVICE_IMPL_CLASS = "com.android.server.appwidget.AppWidgetServiceImpl"
    const val PACKAGE_INSTALLER_SESSION_CLASS = "com.android.server.pm.PackageInstallerSession"
    const val PACKAGE_MANAGER_EXCEPTION_CLASS = "com.android.server.pm.PackageManagerException"

    const val CONSTRUCTOR_METHOD_NAME = "<init>"

    const val PACKAGE_MANAGER_SERVICE = "package"
    const val PACKAGE_MANAGER_NATIVE_SERVICE = "package_native"

    const val GBOARD_PACKAGE_NAME = "com.google.android.inputmethod.latin"
    const val GBOARD_CLASS_NAME = "com.android.inputmethod.latin.LatinIME"

    const val PARAMETER_COUNT_UNKNOWN = -1

    const val INSTALL_FAILED_INVALID_APK = -2
    const val MISSING_EXISTING_BASE_PACKAGE = "Missing existing base package"

    const val ENFORCE_CROSS_USER_MSG_GPI = "get package info"
    const val ENFORCE_CROSS_USER_MSG_GAI = "get application info"
    const val ENFORCE_CROSS_USER_MSG_GPU = "getPackageUid"
}
