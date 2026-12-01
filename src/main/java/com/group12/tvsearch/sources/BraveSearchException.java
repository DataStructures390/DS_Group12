package com.group12.tvsearch.sources;

/** A Brave request was not made or did not succeed. The message is user-facing and never holds a key. */
public final class BraveSearchException extends RuntimeException {
    public BraveSearchException(String userMessage) {
        super(userMessage, null, false, false);
    }
}
