package com.dannygt97.treechopper.client;

import com.dannygt97.treechopper.network.AutoSaplingPayload;
import com.dannygt97.treechopper.tree.TreeChopperConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class TreeChopperClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> syncAutoSaplingPreference());
	}

	public static void setAutoSaplingPlacement(final boolean enabled) {
		TreeChopperConfig.setAutoSaplingPlacement(enabled);
		syncAutoSaplingPreference();
	}

	public static void syncAutoSaplingPreference() {
		if (ClientPlayNetworking.canSend(AutoSaplingPayload.TYPE)) {
			ClientPlayNetworking.send(new AutoSaplingPayload(TreeChopperConfig.isAutoSaplingPlacement()));
		}
	}
}
