package com.extenza.browser.plugins;

import java.io.IOException;

/** Non-exporting signing boundary for locally authored plugin packages. */
public interface PluginPublisherSigner {
    byte[] getPublicKeyEncoded() throws IOException;
    byte[] sign(byte[] payload) throws IOException;
}
