package com.veloquix.botrunner.internal;

import java.net.URI;

/** Downloads the signing keys document from the given URL. */
@FunctionalInterface
public interface KeyFetcher {
    String fetch(URI url) throws Exception;
}
