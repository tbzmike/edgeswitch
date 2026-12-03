# First integration change

The NativeTaskClient overlay removes the direct KissApplication/RootHandler dependency and uses the standalone EdgeWindowRoot transport. The host must wire explicit user consent, lifecycle teardown and cancellation of existing root pipes before activation. This code is not yet part of the EdgeSwitch build. Use the upstream release test transport stub for production, and the upstream debug stub only for tests. The host-side test checks consent gating, not Android window behavior.
