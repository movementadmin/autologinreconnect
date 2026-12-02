package dev.autologin;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 1) Reconnects after an unexpected disconnect (the game shows a DisconnectedScreen;
 *    a manual "Disconnect" goes to the title/server list instead, so it is never retried).
 * 2) Types the configured password into the server's password dialog and presses "Log In".
 */
public class AutoLoginClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("autologin_reconnect");

    private Config config;

    // reconnect state
    private ServerData lastServer;
    private int reconnectTicksLeft = -1;
    private int attempts = 0;

    // login state
    private Screen pendingDialog;
    private int dialogTicksLeft = 0;
    private Screen filledDialog;

    @Override
    public void onInitializeClient() {
        config = Config.load();

        // Remember which server we are on, and reset the retry counter once we are really in.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            ServerData data = mc.getCurrentServer();
            if (data != null) {
                lastServer = data;
            }
            attempts = 0;
            reconnectTicksLeft = -1;
        });

        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof DisconnectedScreen) {
                scheduleReconnect();
            } else if (isDialogScreen(screen)) {
                pendingDialog = screen;
                dialogTicksLeft = 40; // widgets may appear a tick or two late
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    // ---------------------------------------------------------------- reconnect

    private void scheduleReconnect() {
        if (!config.reconnectEnabled || lastServer == null) return;
        if (attempts >= config.maxReconnectAttempts) {
            LOGGER.info("Giving up reconnecting after {} attempts", attempts);
            return;
        }
        attempts++;
        reconnectTicksLeft = config.reconnectDelaySeconds * 20 * attempts;
        LOGGER.info("Disconnected - reconnect attempt {}/{} in {}s", attempts,
                config.maxReconnectAttempts, reconnectTicksLeft / 20);
    }

    private void tickReconnect(Minecraft mc) {
        if (reconnectTicksLeft < 0) return;
        // Only continue while we are still on the disconnected screen.
        // If the user pressed Back or went somewhere else, cancel.
        if (!(currentScreen(mc) instanceof DisconnectedScreen)) {
            reconnectTicksLeft = -1;
            return;
        }
        if (--reconnectTicksLeft > 0) return;
        reconnectTicksLeft = -1;

        ServerData data = lastServer;
        ServerAddress address = ServerAddress.parseString(data.ip);
        // NOTE: if this signature differs in 26.3, adjust here (see README).
        ConnectScreen.startConnecting(currentScreen(mc), mc, address, data, false, null);
    }

    /** In 26.2+ the open screen lives on Minecraft#gui, not on Minecraft itself. */
    private static Screen currentScreen(Minecraft mc) {
        return mc.gui.screen();
    }

    // ---------------------------------------------------------------- auto login

    private static boolean isDialogScreen(Screen screen) {
        // Matches the vanilla dialog screens (server-sent dialogs such as the one in the screenshot).
        return screen.getClass().getSimpleName().contains("Dialog")
                && !(screen instanceof DisconnectedScreen);
    }

    private void tickLogin(Minecraft mc) {
        if (pendingDialog == null) return;
        if (currentScreen(mc) != pendingDialog || dialogTicksLeft-- <= 0) {
            pendingDialog = null;
            return;
        }
        if (!config.autoLoginEnabled || pendingDialog == filledDialog) return;

        ServerData server = mc.getCurrentServer();
        String password = config.passwordFor(server == null ? null : server.ip);
        if (password == null) {
            pendingDialog = null; // no password configured for this server: never type anything
            return;
        }

        List<AbstractWidget> widgets = new ArrayList<>();
        collect(pendingDialog.children(), widgets);

        EditBox box = null;
        Button loginButton = null;
        String wanted = config.loginButtonText.toLowerCase(Locale.ROOT);
        for (AbstractWidget w : widgets) {
            if (w instanceof EditBox eb && box == null) {
                box = eb;
            } else if (w instanceof Button b
                    && b.getMessage().getString().toLowerCase(Locale.ROOT).equals(wanted)) {
                loginButton = b;
            }
        }
        if (box == null) return; // not there yet, try again next tick

        box.setValue(password);
        filledDialog = pendingDialog;
        LOGGER.info("Filled password dialog");

        if (config.pressLoginButton && loginButton != null && loginButton.active) {
            // Enter on a focused button == clicking it.
            loginButton.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0));
        }
        pendingDialog = null;
    }

    private static void collect(List<? extends GuiEventListener> listeners, List<AbstractWidget> out) {
        for (GuiEventListener l : listeners) {
            if (l instanceof AbstractWidget w) out.add(w);
            if (l instanceof ContainerEventHandler c) collect(c.children(), out);
        }
    }

    private void tick(Minecraft mc) {
        tickReconnect(mc);
        tickLogin(mc);
    }
}
