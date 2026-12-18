package com.nanacocoa.server.member.entity;

public enum EmailReceiveConsent {
    Y,
    N;

    @com.fasterxml.jackson.annotation.JsonCreator
    public static EmailReceiveConsent fromJson(String value) {
        return valueOf(value);
    }
}
