package dev.robocode.tankroyale.botapi.internal;

interface IStopResumeListener {
    void onStop();

    void onResume();

    void onMaxSpeedChanged();
}
