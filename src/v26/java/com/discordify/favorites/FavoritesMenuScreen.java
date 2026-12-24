package com.discordify.favorites;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class FavoritesMenuScreen extends Screen {
    private static final int ROW_HEIGHT = 22;
    private static final int ROW_GAP = 6;
    private static final int TOP_PADDING = 20;
    private static final int REMOVE_WIDTH = 24;
    private static final int MARGIN = 20;

    private final Consumer<String> onInsert;
    private final FavoritesStorage storage;
    private List<Button> rowButtons = List.of();
    private Button removeButton;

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
        var buttons = new java.util.ArrayList<Button>();
        for (int i = 0; i < urls.size(); i++) {
            String url = urls.get(i);
            String label = url.length() > 60 ? url.substring(0, 60) + "..." : url;
            Button row = new Button(
                    MARGIN, y, buttonWidth, ROW_HEIGHT,
                    Component.literal(label),
                    b -> {
                        onInsert.accept(url);
                        Minecraft.getInstance().setScreen(null);
                    });
            row.setTooltip(Component.literal(url));
            addWidget(row);
            buttons.add(row);

            Button remove = new Button(
                    width - MARGIN - REMOVE_WIDTH, y, REMOVE_WIDTH, ROW_HEIGHT,
                    Component.literal("×"),
                    b -> {
                        storage.remove(i);
                        rebuildRows();
                    });
            addWidget(remove);
            y += ROW_HEIGHT + ROW_GAP;
        }
        rowButtons = List.copyOf(buttons);
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, Component.literal("GIF Favorites"), width / 2, 12, 0xFFFFFF);
        if (storage.getAll().isEmpty()) {
            graphics.drawCenteredString(font, Component.literal("No favorites yet."), width / 2, height / 2, 0x808080);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}
