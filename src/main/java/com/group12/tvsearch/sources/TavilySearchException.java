package com.group12.tvsearch.sources;

/** Safe reason only; never attach provider bodies or credentials. */
public final class TavilySearchException extends RuntimeException {
    public TavilySearchException(String message) { super(message); }
}
