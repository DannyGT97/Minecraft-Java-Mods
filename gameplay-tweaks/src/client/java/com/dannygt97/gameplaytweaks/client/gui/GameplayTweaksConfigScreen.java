package com.dannygt97.gameplaytweaks.client.gui;

import java.util.List;
import java.util.Locale;

import com.dannygt97.gameplaytweaks.client.config.GameplayTweaksConfig;
import com.dannygt97.gameplaytweaks.config.RenewableVaultsConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;

public final class GameplayTweaksConfigScreen extends SettingsScreen {
	/** Vault renewal times offered by the cycle button, in ticks (6000 = 5 minutes, 48000 is the default). */
	private static final int[] VAULT_COOLDOWN_PRESETS = {6000, 12000, 24000, 48000, 72000, 144000};

	public GameplayTweaksConfigScreen(Screen parent) {
		super(parent, Component.translatable("gameplaytweaks.config.title"), "gameplaytweaks", List.of(
			new Category(
				Component.translatable("gameplaytweaks.config.category.fog"),
				Component.translatable("gameplaytweaks.config.category.fog.desc"),
				List.of(
					Option.toggle("gameplaytweaks.config.fog.overworld", () -> !GameplayTweaksConfig.isFogDisabled("overworld"),
						value -> GameplayTweaksConfig.setFogDisabled("overworld", !value), () -> true),
					Option.toggle("gameplaytweaks.config.fog.nether", () -> !GameplayTweaksConfig.isFogDisabled("nether"),
						value -> GameplayTweaksConfig.setFogDisabled("nether", !value), () -> true),
					Option.toggle("gameplaytweaks.config.fog.end", () -> !GameplayTweaksConfig.isFogDisabled("end"),
						value -> GameplayTweaksConfig.setFogDisabled("end", !value), () -> true)
				)
			),
			new Category(
				Component.translatable("gameplaytweaks.config.category.lighting"),
				Component.translatable("gameplaytweaks.config.category.lighting.desc"),
				List.of(
					Option.toggle("gameplaytweaks.config.fullbright", GameplayTweaksConfig::isFullbrightEnabled,
						GameplayTweaksConfig::setFullbrightEnabled, () -> true),
					Option.toggle("gameplaytweaks.config.light_mesh", GameplayTweaksConfig::isLightMeshEnabled,
						GameplayTweaksConfig::setLightMeshEnabled, () -> true),
					Option.cycle("gameplaytweaks.config.light_mesh_opacity", GameplayTweaksConfig::getLightMeshOpacity,
						GameplayTweaksConfig::setLightMeshOpacity, new int[] {10, 25, 50, 75, 100}, GameplayTweaksConfig::isLightMeshEnabled))
			),
			new Category(
				Component.translatable("gameplaytweaks.config.category.gameplay"),
				Component.translatable("gameplaytweaks.config.category.gameplay.desc"),
				List.of(Option.toggle("gameplaytweaks.config.bridging", GameplayTweaksConfig::isBridgingEnabled,
					GameplayTweaksConfig::setBridgingEnabled, () -> true),
					Option.toggle("gameplaytweaks.config.villager_inventory", GameplayTweaksConfig::isVillagerInventoryEnabled,
					GameplayTweaksConfig::setVillagerInventoryEnabled, () -> true),
					Option.toggle("gameplaytweaks.config.protect_budding_amethyst", GameplayTweaksConfig::isBuddingAmethystProtected,
					GameplayTweaksConfig::setBuddingAmethystProtected, () -> true))
			),
			new Category(
				Component.translatable("gameplaytweaks.config.category.trial_chambers"),
				Component.translatable("gameplaytweaks.config.category.trial_chambers.desc"),
				List.of(
					Option.toggle("gameplaytweaks.config.renewable_vaults", RenewableVaultsConfig::isEnabled,
						RenewableVaultsConfig::setEnabled, () -> true),
					vaultCooldownOption()
				)
			)
		), () -> {
			GameplayTweaksConfig.setFogDisabled("overworld", false);
			GameplayTweaksConfig.setFogDisabled("nether", false);
			GameplayTweaksConfig.setFogDisabled("end", false);
			GameplayTweaksConfig.setFullbrightEnabled(false);
			GameplayTweaksConfig.setBridgingEnabled(false);
			GameplayTweaksConfig.setLightMeshEnabled(false);
			GameplayTweaksConfig.setLightMeshOpacity(100);
			GameplayTweaksConfig.setVillagerInventoryEnabled(false);
			GameplayTweaksConfig.setBuddingAmethystProtected(false);
			RenewableVaultsConfig.resetToDefaults();
		});
	}

	/** A button that steps to the next preset longer than the current renewal time, wrapping around. */
	private static Option vaultCooldownOption() {
		return new Option(
			() -> Component.translatable("gameplaytweaks.config.vault_cooldown", formatMinutes(RenewableVaultsConfig.getCooldownTicks())),
			() -> {
				int current = RenewableVaultsConfig.getCooldownTicks();
				int next = VAULT_COOLDOWN_PRESETS[0];
				for (int preset : VAULT_COOLDOWN_PRESETS) {
					if (preset > current) {
						next = preset;
						break;
					}
				}
				RenewableVaultsConfig.setCooldownTicks(next);
			},
			RenewableVaultsConfig::isEnabled
		);
	}

	/** Real-time minutes (1200 ticks each); a value edited by hand in the file may not be a whole number. */
	private static String formatMinutes(int ticks) {
		double minutes = ticks / 1200.0;
		if (minutes == Math.rint(minutes)) {
			return (long) minutes + " min";
		}
		return String.format(Locale.ROOT, "%.1f min", minutes);
	}
}
