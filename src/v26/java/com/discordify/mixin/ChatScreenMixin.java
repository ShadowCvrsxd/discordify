package com.discordify.mixin;

import com.discordify.favorites.FavoritesMenuScreen;
import com.discordify.favorites.FavoritesStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.RenderableWidget;
import net.minecraft.client.gui.components.TextInputWidget;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a "Favorites" button to the chat screen. Clicking it opens the
 * {@link FavoritesMenuScreen}; selecting a row inserts the URL into the chat
 * input field without an extra leading space.
 * <p>
 * MC 26.3 (Yarn mappings): chat input field is {@code chatInput}; closing uses
 * {@link Minecraft#getInstance()#setScreenAndShow}.
 */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Shadow private TextInputWidget chatInput;
    @Shadow private int width;
    @Shadow private int height;
    @Shadow private void addRenderableWidget(RenderableWidget widget);
    @Shadow private void setScreenAndShow(Screen screen);

    private static FavoritesStorage storage;

    public static void setStorage(FavoritesStorage favoritesStorage) {
        storage = favoritesStorage;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        if (storage == null) return;
        int buttonWidth = 100;
        int buttonHeight = 20;
        Button favorites = Button.builder(
                Component.literal("Favorites"),
                b -> {
                    Minecraft.getInstance().setScreen(new FavoritesMenuScreen(url -> {
                        chatInput.setValue(url);
                        Minecraft.getInstance().setScreenAndShow(null);
                    }, storage));
                })
                .bounds(width - buttonWidth - 8, height - buttonHeight - 8, buttonWidth, buttonHeight)
                .build();
        addRenderableWidget(favorites);
    }
}
