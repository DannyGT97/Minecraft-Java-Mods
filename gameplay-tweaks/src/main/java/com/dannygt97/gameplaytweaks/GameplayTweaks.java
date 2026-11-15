package com.dannygt97.gameplaytweaks;

import com.dannygt97.gameplaytweaks.config.RenewableVaultsConfig;
import com.dannygt97.gameplaytweaks.network.VillagerInventoryNetworking;
import net.fabricmc.api.ModInitializer;

public final class GameplayTweaks implements ModInitializer {
	@Override
	public void onInitialize() {
		RenewableVaultsConfig.load();
		VillagerInventoryNetworking.init();
	}
}
