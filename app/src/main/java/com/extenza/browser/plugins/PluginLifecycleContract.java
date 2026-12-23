package com.extenza.browser.plugins;

/** Versioned, host-owned JavaScript lifecycle callback contract. */
final class PluginLifecycleContract {
    static final int VERSION = 1;
    private static final String PLUGIN_OBJECT = "globalThis.extenzaPlugin";

    private PluginLifecycleContract() { }

    static String startScript() {
        return "(async()=>{const p=" + PLUGIN_OBJECT
                + ";if(p&&typeof p.onStart==='function'){await p.onStart();}})()";
    }

    static String stopScript() {
        return "(async()=>{const p=" + PLUGIN_OBJECT
                + ";if(p&&typeof p.onStop==='function'){await p.onStop();}})()";
    }
}
