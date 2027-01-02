package com.vanbooster.app.data;

interface IVanBoosterUserService {
    String getRuntimeInfo() = 1;
    String setGameMode(String packageName, String mode) = 2;
    String performDeviceAction(String action, String value) = 3;
    String probeTelemetry(String packageName) = 4;
    String sampleTelemetry(String packageName) = 5;
    void destroy() = 16777114;
}
