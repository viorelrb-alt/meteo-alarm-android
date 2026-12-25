package androidx.test.runner.lifecycle;
public final class ActivityLifecycleMonitorRegistry { static ActivityLifecycleMonitor i; public static void registerInstance(ActivityLifecycleMonitor x) { i = x; } public static ActivityLifecycleMonitor getInstance() { return i; } }
