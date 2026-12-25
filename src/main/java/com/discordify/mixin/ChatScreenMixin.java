package com.discordify.mixin;

import com.discordify.favorites.FavoritesMenuScreen;
import com.discordify.favorites.FavoritesStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.TextFieldWidget;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Shadow private TextFieldWidget chatField;
    @Shadow private int width;
    @Shadow private int height;
    @Shadow public abstract boolean addRenderableWidget(Button button);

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
                        chatField.setValue(url);
                        Minecraft.getInstance().setScreen(null);
                    }, storage));
                })
                .bounds(width - buttonWidth - 8, height - buttonHeight - 8, buttonWidth, buttonHeight)
                .build();
        addRenderableWidget(favorites);
    }
}
