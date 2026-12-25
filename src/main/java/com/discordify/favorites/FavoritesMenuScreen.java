package com.discordify.favorites;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Screen listing saved GIF favorite URLs.
 * <p>
 * Each row is a button: clicking it inserts the URL into chat via
 * {@link #onInsert} and closes the screen. A small "×" button on the row
 * removes the favorite from {@link FavoritesStorage} and rebuilds the list.
 * <p>
 * Pure {@link Screen} API (no mixins, no SRG names); shared between
 * src/main (MC 1.21.11) and src/v26 (MC 26.3).
 */
public class FavoritesMenuScreen extends Screen {
    private static final int ROW_HEIGHT = 22;
    private static final int ROW_GAP = 6;
    private static final int TOP_PADDING = 20;
    private static final int REMOVE_WIDTH = 24;
    private static final int MAX_URL_DISPLAY = 64;

    private final Consumer<String> onInsert;
    private FavoritesStorage storage;
    private List<String> urls = List.of();

    public FavoritesMenuScreen(Consumer<String> onInsert) {
        super(Component.literal("GIF Favorites"));
        this.onInsert = onInsert;
    }

    public void setStorage(FavoritesStorage storage) {
        this.storage = storage;
        refreshUrls();
    }

    private void refreshUrls() {
        this.urls = storage == null ? List.of() : storage.getAll();
    }

    @Override
    protected void init() {
        refreshUrls();
        clearWidgets();
        int y = TOP_PADDING;
        int rowX = this.width / 2 - 160;
        int removeX = this.width / 2 + 140;
        for (int i = 0; i < urls.size(); i++) {
            String url = urls.get(i);
            String display = truncate(url, MAX_URL_DISPLAY);
            int rowIndex = i;
            // main row: insert the URL into chat and close
            addRenderableWidget(Button.builder(Component.literal(display), button -> {
                onInsert.accept(url);
                Minecraft.getInstance().setScreen(null);
            }).bounds(rowX, y, 280, ROW_HEIGHT).build());
            // remove button: delete from storage and rebuild
            addRenderableWidget(Button.builder(Component.literal("×"), button -> {
                if (storage != null) {
                    storage.remove(rowIndex);
                }
                refreshUrls();
                init();
            }).bounds(removeX, y, REMOVE_WIDTH, ROW_HEIGHT).build());
            y += ROW_HEIGHT + ROW_GAP;
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        String title = this.title.getString();
        int titleWidth = this.font.width(title);
        guiGraphics.drawString(this.font, title, (this.width - titleWidth) / 2.0F, TOP_PADDING - 14, 0xFFFFFF);
        if (urls.isEmpty()) {
            String empty = "No favorites yet.";
            int emptyWidth = this.font.width(empty);
            guiGraphics.drawString(this.font, empty, (this.width - emptyWidth) / 2.0F, this.height / 2, 0x808080);
        }
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    /* ---------- helpers ---------- */

    private static String truncate(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, max - 3) + "...";
    }
}
