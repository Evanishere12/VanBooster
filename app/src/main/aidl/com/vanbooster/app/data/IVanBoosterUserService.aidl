package com.vanbooster.app.data;

interface IVanBoosterUserService {
    String getRuntimeInfo() = 1;
    String setGameMode(String packageName, String mode) = 2;
    void destroy() = 16777114;
}
