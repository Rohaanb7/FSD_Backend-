package com.example.jwtauth.security;

/*
 * Internal token pair. This object is used between the service and controller;
 * it is never returned as JSON to the browser.
 */
public record AuthTokens(String accessToken, String refreshToken) {}
