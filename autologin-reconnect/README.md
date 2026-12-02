# AutoLogin & Reconnect (Fabric, Minecraft 26.3)

Client-side mod:
1. Reconnects automatically after an unexpected disconnect (kick, timeout, server restart).
   A manual "Disconnect" is never retried. Delay grows each attempt (5s, 10s, 15s...), max 10 attempts.
2. Types your password into the server's "Enter your Password" dialog and presses "Log In".

## Build
Needs JDK 25 and Gradle 9.6+.

    gradle wrapper --gradle-version 9.6.0     # once
    ./gradlew build

Jar: build/libs/autologin-reconnect-1.0.0+26.3.jar -> put in .minecraft/mods with Fabric API (0.165.0+26.3).

## Config  (.minecraft/config/autologin_reconnect.json, created on first launch)
    "passwords": { "play.myserver.net": "hunter2", "*": "used-for-any-server" }

The mod only types a password on servers listed here (or "*"). Passwords are stored in plain text.
Use the same address as in your server list.

## If it doesn't compile
26.3 is new and I could not compile against it. The three most likely spots:
- `ConnectScreen.startConnecting(...)` arguments (AutoLoginClient.tickReconnect)
- `new KeyEvent(key, scancode, modifiers)` (AutoLoginClient.tickLogin)
- `isDialogScreen` matches class names containing "Dialog"; adjust if the dialog class is named differently
