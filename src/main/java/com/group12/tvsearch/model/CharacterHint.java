package com.group12.tvsearch.model;

/** A lookup suggestion, never proof of a series identity. */
public record CharacterHint(String work, MediaType mediaType, String character, boolean searched, String label) {
    public enum MediaType { LIVE_ACTION, ANIMATION }
}
