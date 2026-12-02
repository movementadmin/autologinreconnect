package dev.autologin;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Plain JSON config at .minecraft/config/autologin_reconnect.json */
public class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE =
            FabricLoader.getInstance().getConfigDir().resolve("autologin_reconnect.json");

    public boolean reconnectEnabled = true;
    /** Seconds before the first reconnect attempt; grows by this much each failed attempt. */
    public int reconnectDelaySeconds = 5;
    public int maxReconnectAttempts = 10;

    public boolean autoLoginEnabled = true;
    /** Server address (as in your server list, lowercase) -> password. "*" = used for any server. */
    public Map<String, String> passwords = new HashMap<>();
    /**
     * Labels of the dialog button to press after typing the password. Any of them matches.
     * Case and spaces are ignored, so "Log In" and "Login" are the same label.
     */
    public java.util.List<String> loginButtonTexts =
            new java.util.ArrayList<>(java.util.List.of("Login", "Sign In"));
    /** Press the login button after typing the password. */
    public boolean pressLoginButton = true;

    public String passwordFor(String serverAddress) {
        if (serverAddress != null) {
            String p = passwords.get(serverAddress.toLowerCase(Locale.ROOT));
            if (p != null && !p.isEmpty()) return p;
        }
        String fallback = passwords.get("*");
        return (fallback == null || fallback.isEmpty()) ? null : fallback;
    }

    public static Config load() {
        try {
            if (Files.exists(FILE)) {
                Config c = GSON.fromJson(Files.readString(FILE), Config.class);
                if (c != null) return c;
            }
        } catch (Exception e) {
            AutoLoginClient.LOGGER.warn("Could not read config, using defaults", e);
        }
        Config c = new Config();
        c.passwords.put("example.server.net", "change-me");
        c.save();
        return c;
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException e) {
            AutoLoginClient.LOGGER.warn("Could not save config", e);
        }
    }
}
