package com.discordify.mixin;

import com.discordify.favorites.FavoritesMenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a "Favorites" button to the chat screen (MC 26.3).
 * <p>
 * Clicking it opens {@link FavoritesMenuScreen} with an {@code onInsert}
 * callback that inserts the chosen URL into the chat input box.
 */
@Mixin(value = ChatScreen.class, priority = 1001)
public abstract class ChatScreenMixin {
    @Shadow
    protected EditBox input;

    @Shadow
    public int width;

    @Shadow
    public int height;

    @Shadow
    protected <T extends net.minecraft.client.gui.components.Renderable & net.minecraft.client.gui.components.events.GuiEventListener & net.minecraft.client.gui.narration.NarratableEntry> T addRenderableWidget(T);

    @Inject(method = "init", at = @At("TAIL"))
    private void addFavoritesButton(CallbackInfo ci) {
        int buttonX = this.width / 2 - 100;
        int buttonY = this.height - 30;
        addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.literal("Favorites"),
                button -> {
                    FavoritesMenuScreen favorites = new FavoritesMenuScreen(url -> {
                        input.insertText(url);
                        Minecraft.getInstance().setScreenAndShow(null);
                    });
                    Minecraft.getInstance().setScreenAndShow(favorites);
                })
                .bounds(buttonX, buttonY, 200, 20)
                .build());
    }
}
