package com.dannygt97.treechopper;

import com.dannygt97.treechopper.tree.FellingHandler;
import com.dannygt97.treechopper.tree.PlayerPlacedBlocks;
import com.dannygt97.treechopper.tree.TreeChopperConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import com.dannygt97.treechopper.network.AutoSaplingPayload;

public final class TreeChopper implements ModInitializer {
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("treechopper", path);
    }

    @Override
    public void onInitialize() {
		TreeChopperConfig.load();
        PayloadTypeRegistry.serverboundPlay().register(AutoSaplingPayload.TYPE, AutoSaplingPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AutoSaplingPayload.TYPE, (payload, context) ->
            context.server().execute(() -> FellingHandler.setAutoSaplingPreference(context.player().getUUID(), payload.enabled()))
        );
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
            FellingHandler.clearAutoSaplingPreference(handler.player.getUUID())
        );
        PlayerPlacedBlocks.init();
        FellingHandler.init();
    }
}
