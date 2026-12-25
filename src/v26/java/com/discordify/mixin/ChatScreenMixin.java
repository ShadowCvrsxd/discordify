package com.discordify.mixin;

import com.discordify.favorites.FavoritesMenuScreen;
import com.discordify.favorites.FavoritesStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {
    public ChatScreenMixin(Component title) {
        super(title);
    }

    private static FavoritesStorage storage;
    private static Object storedChatField;

    @Inject(method = "init", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        if (storage == null) {
            Path storageFile = Minecraft.getInstance().gameDirectory
                    .toPath().resolve("discordify/favorites.json");
            storage = new FavoritesStorage(storageFile);
        }
        storedChatField = resolveChatField(this);
        int buttonWidth = 100;
        int buttonHeight = 20;
        Button favorites = Button.builder(
                Component.literal("Favorites"),
                b -> {
                    Minecraft.getInstance().setScreenAndShow(new FavoritesMenuScreen(url -> {
                        setValue(storedChatField, url);
                        Minecraft.getInstance().setScreenAndShow(null);
                    }, storage));
                })
                .bounds(width - buttonWidth - 8, height - buttonHeight - 8, buttonWidth, buttonHeight)
                .build();
        addRenderableWidget(favorites);
    }

    private static Object resolveChatField(Object screen) {
        String[] names = {"chatField", "input", "editBox", "messageInput", "chatInput"};
        for (String name : names) {
            try {
                java.lang.reflect.Field f = ChatScreen.class.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(screen);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static void setValue(Object field, String url) {
        if (field == null) return;
        try {
            java.lang.reflect.Method m = field.getClass().getMethod("setValue", String.class);
            m.invoke(field, url);
        } catch (Exception ignored) {
        }
    }
}
