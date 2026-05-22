package com.att.tdp.issueflow.auth;

import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TokenDenyList {

    private final Set<String> deniedTokens = ConcurrentHashMap.newKeySet();

    public void add(String token) {
        deniedTokens.add(token);
    }

    public boolean contains(String token) {
        return deniedTokens.contains(token);
    }
}
