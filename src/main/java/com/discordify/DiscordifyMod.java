package com.discordify;

import com.discordify.chat.EmbedManager;
import com.discordify.favorites.FavoritesStorage;
import com.discordify.mixin.ChatScreenMixin;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

import java.nio.file.Path;

public class DiscordifyMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> EmbedManager.INSTANCE.closeAll());
        Path storageFile = net.minecraft.client.Minecraft.getInstance().gameDirectory
                .toPath().resolve("discordify/favorites.json");
        ChatScreenMixin.setStorage(new FavoritesStorage(storageFile));
    }
}
