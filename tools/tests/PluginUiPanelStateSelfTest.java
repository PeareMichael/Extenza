package com.extenza.browser.plugins;

/** Dependency-free regression tests for host-owned plugin panel state. */
public final class PluginUiPanelStateSelfTest {
    public static void main(String[] args) {
        PluginUiPanelState.clear("com.extenza.admin-diagnostics");
        if (PluginUiPanelState.get() != null) throw new AssertionError("state should start empty");
        PluginUiPanelState.publish("com.extenza.admin-diagnostics",
                "Admin Diagnostics", "4 passed");
        PluginUiPanelState.Panel panel = PluginUiPanelState.get();
        if (panel == null
                || !"com.extenza.admin-diagnostics".equals(panel.getPluginId())
                || !"Admin Diagnostics".equals(panel.getTitle())
                || !"4 passed".equals(panel.getMessage())) {
            throw new AssertionError("published report was not preserved");
        }
        PluginUiPanelState.clear("com.example.other");
        if (PluginUiPanelState.get() == null) {
            throw new AssertionError("another plugin must not clear this report");
        }
        PluginUiPanelState.clear("com.extenza.admin-diagnostics");
        if (PluginUiPanelState.get() != null) {
            throw new AssertionError("matching plugin should clear its report");
        }
        System.out.println("PluginUiPanelStateSelfTest: PASS");
    }
}
