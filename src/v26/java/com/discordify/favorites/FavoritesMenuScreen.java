package com.discordify.favorites;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Screen listing saved GIF favorite URLs (MC 26.3 port).
 * <p>
 * Uses 26.3 Screen API: {@link Button#builder}, {@link Screen#addRenderableWidget},
 * {@link Screen#extractRenderState}, {@link GuiGraphicsExtractor#centeredText}.
 * Avoids 1.21.11-only members ({@code new Button}, {@code setTooltip},
 * {@code addWidget}, {@code render}, {@code renderBackground},
 * {@code drawCenteredString}).
 */
public class FavoritesMenuScreen extends Screen {
    private static final int ROW_HEIGHT = 22;
    private static final int ROW_GAP = 6;
    private static final int TOP_PADDING = 20;
    private static final int REMOVE_WIDTH = 24;
    private static final int MARGIN = 20;

    private final Consumer<String> onInsert;
    private final FavoritesStorage storage;

    public FavoritesMenuScreen(Consumer<String> onInsert, FavoritesStorage storage) {
        super(Component.literal("GIF Favorites"));
        this.onInsert = onInsert;
        this.storage = storage;
    }

    @Override
    protected void init() {
        super.init();
        rebuildRows();
    }

    private void rebuildRows() {
        clearWidgets();
        List<String> urls = storage.getAll();
        int y = TOP_PADDING;
        int buttonWidth = width - MARGIN * 2 - REMOVE_WIDTH - 4;
        for (int i = 0; i < urls.size(); i++) {
            String url = urls.get(i);
            String label = url.length() > 60 ? url.substring(0, 60) + "..." : url;
            final int rowIndex = i;
            // main row: insert URL into chat and close
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                onInsert.accept(url);
                Minecraft.getInstance().setScreenAndShow(null);
            }).bounds(MARGIN, y, buttonWidth, ROW_HEIGHT).build());
            // remove button
            addRenderableWidget(Button.builder(Component.literal("×"), b -> {
                storage.remove(rowIndex);
                rebuildRows();
            }).bounds(width - MARGIN - REMOVE_WIDTH, y, REMOVE_WIDTH, ROW_HEIGHT).build());
            y += ROW_HEIGHT + ROW_GAP;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
        extractor.centeredText(font, "GIF Favorites", width / 2, 12, 0xFFFFFF);
        if (storage.getAll().isEmpty()) {
            extractor.centeredText(font, "No favorites yet.", width / 2, height / 2, 0x808080);
        }
    }
}
