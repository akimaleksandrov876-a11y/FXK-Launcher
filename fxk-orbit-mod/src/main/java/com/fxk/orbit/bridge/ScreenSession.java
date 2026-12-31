package com.fxk.orbit.bridge;

import com.fxk.orbit.OrbitClient;
import com.fxk.orbit.gpu.Canvas;
import com.fxk.orbit.ui.Menu;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

/** Keep the original Screen as the owner so FXK's key bindings and Skins' parent navigation still work. */
public final class ScreenSession implements Menu.Host {
    private static final Menu.Navigation main = new Menu.Navigation(), secondary = new Menu.Navigation();
    private static final Path favorites = FabricLoader.getInstance().getConfigDir().resolve("fxkorbit-pins.txt");
    private static final Set<String> pins = readPins();
    private static Canvas canvas;
    private static boolean fallback;

    private final MinecraftClient client = MinecraftClient.getInstance();
    private final Screen screen;
    private VisualCatalog catalog;
    private Menu menu;
    private long frame;

    public ScreenSession(Screen screen) { this.screen = screen; }

    public static Canvas canvas() {
        if (canvas == null) canvas = new Canvas();
        return canvas;
    }

    public boolean draw(DrawContext context, int x, int y) {
        if (fallback) return false;
        try {
            if (menu == null) {
                catalog = new VisualCatalog(screen);
                menu = new Menu(catalog, this, catalog.second(), catalog.second() ? secondary : main, pins);
            }
            context.draw();
            long now = System.nanoTime();
            float delta = frame == 0 ? 1/60f : (now - frame)/1_000_000_000f;
            frame = now;
            menu.draw(canvas(), screen.width, screen.height, x, y, delta);
            return true;
        } catch (RuntimeException | LinkageError e) {
            failed(e);
            return false;
        }
    }

    public boolean input(Consumer<Menu> action) {
        if (fallback || menu == null) return false;
        try { action.accept(menu); }
        catch (RuntimeException | LinkageError e) { failed(e); }
        return true;
    }

    private static void failed(Throwable error) {
        fallback = true;
        OrbitClient.LOG.error("Orbit: reverting to FXKVisual's original ClickGUI", error);
    }

    @Override public String readClipboard() { return client.keyboard.getClipboard(); }
    @Override public void writeClipboard(String text) { client.keyboard.setClipboard(text); }
    @Override public void park(){ParkBridge.open();}
    @Override public String parkLabel(){return ParkBridge.button();}

    @Override public void close() {
        catalog.save();
        if (client.currentScreen == screen) client.setScreen((Screen)catalog.parent());
    }

    @Override public void alternate() {
        try {
            var next = Class.forName("com.fxk.clickgui.FXKClickGui2Screen").getConstructor(Screen.class);
            client.setScreen((Screen)next.newInstance(screen));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to open FXKVisual's F9 screen", e);
        }
    }

    private static Set<String> readPins() {
        var result = new LinkedHashSet<String>();
        try {
            if (Files.isRegularFile(favorites)) result.addAll(Files.readAllLines(favorites));
        } catch (IOException e) {
            OrbitClient.LOG.warn("Could not read Orbit favorites", e);
        }
        return result;
    }

    @Override public void savePins(Set<String> ids) {
        try {
            Files.createDirectories(favorites.getParent());
            Path temp = favorites.resolveSibling(favorites.getFileName() + ".tmp");
            Files.write(temp, ids);
            Files.move(temp, favorites, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            OrbitClient.LOG.warn("Could not save Orbit favorites", e);
        }
    }

    public static void shutdown() {
        if (canvas != null) canvas.close();
        canvas = null;
    }
}
