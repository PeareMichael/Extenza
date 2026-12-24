package com.extenza.browser.plugins;

/** Dependency-free tests for the versioned host lifecycle dispatch contract. */
public final class PluginLifecycleContractSelfTest {
    public static void main(String[] args) {
        equal(1, PluginLifecycleContract.VERSION);
        contains(PluginLifecycleContract.startScript(), "globalThis.extenzaPlugin");
        contains(PluginLifecycleContract.startScript(), "p.onStart==='function'");
        contains(PluginLifecycleContract.startScript(), "await p.onStart()");
        contains(PluginLifecycleContract.stopScript(), "globalThis.extenzaPlugin");
        contains(PluginLifecycleContract.stopScript(), "p.onStop==='function'");
        contains(PluginLifecycleContract.stopScript(), "await p.onStop()");
        if (PluginLifecycleContract.startScript().contains("onStop")) {
            throw new AssertionError("Start dispatch must not invoke stop");
        }
        if (PluginLifecycleContract.stopScript().contains("onStart")) {
            throw new AssertionError("Stop dispatch must not invoke start");
        }
        System.out.println("PluginLifecycleContract: 8 assertions passed");
    }

    private static void contains(String value, String expected) {
        if (!value.contains(expected)) throw new AssertionError("Missing lifecycle fragment: " + expected);
    }

    private static void equal(int expected, int actual) {
        if (expected != actual) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
