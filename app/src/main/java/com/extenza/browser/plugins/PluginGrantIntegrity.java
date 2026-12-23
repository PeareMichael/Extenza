package com.extenza.browser.plugins;

import java.io.IOException;

/** Key-backed authenticator for persistent permission state. */
public interface PluginGrantIntegrity {
    byte[] sign(byte[] payload) throws IOException;
    boolean verify(byte[] payload, byte[] authenticationTag) throws IOException;
}
