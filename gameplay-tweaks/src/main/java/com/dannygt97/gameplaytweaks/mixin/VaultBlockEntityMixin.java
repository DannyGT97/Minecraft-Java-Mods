package com.dannygt97.gameplaytweaks.mixin;

import java.util.Map;
import java.util.UUID;

import com.dannygt97.gameplaytweaks.vault.VaultRewardTimestamps;
import com.mojang.serialization.Codec;

import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultServerData;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Persists the per-player reward timestamps VaultServerDataMixin tracks, alongside the vault's
// own vanilla NBT, so a claim's age survives a world reload instead of resetting to "just now"
// (or being forgotten entirely) every time the chunk unloads and reloads.
//
// The only thing left in the world is this one extra key on the vault block entity. Vanilla ignores
// keys it does not know and drops them the next time the vault is saved, so removing Gameplay Tweaks
// (or switching the feature off) leaves nothing that changes vanilla vault behavior.
@Mixin(VaultBlockEntity.class)
public abstract class VaultBlockEntityMixin {
	private static final String TAG_REWARD_TIMESTAMPS = "gameplaytweaks_reward_timestamps";
	// Keys written by this feature while it lived in the standalone Renewable Trial Chambers mod and,
	// before that, inside Vanilla Horizons. Read as fallbacks so worlds that used either keep their
	// claim ages; they are dropped on the next save.
	private static final String STANDALONE_TAG_REWARD_TIMESTAMPS = "renewabletrialchambers_reward_timestamps";
	private static final String LEGACY_TAG_REWARD_TIMESTAMPS = "vanillahorizons_reward_timestamps";
	private static final Codec<Map<UUID, Long>> TIMESTAMPS_CODEC = Codec.unboundedMap(Codec.STRING.xmap(UUID::fromString, UUID::toString), Codec.LONG);

	// The field itself, not getServerData(): that getter returns null while the block entity has no
	// level yet, and chunk loading runs loadAdditional before the level is assigned. Vanilla's own
	// loadAdditional/saveAdditional read the field directly for the same reason.
	@Shadow
	@Final
	private VaultServerData serverData;

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void gameplaytweaks$saveRewardTimestamps(final ValueOutput output, final CallbackInfo ci) {
		VaultRewardTimestamps data = (VaultRewardTimestamps) this.serverData;
		Map<UUID, Long> timestamps = data.gameplaytweaks$rewardTimestamps();
		// A stamp only matters for someone still in the vanilla set; anyone vanilla's 128-entry cap
		// evicted (or a stale key read from an old save) would otherwise be kept forever.
		timestamps.keySet().retainAll(data.gameplaytweaks$rewardedPlayers());
		if (!timestamps.isEmpty()) {
			output.store(TAG_REWARD_TIMESTAMPS, TIMESTAMPS_CODEC, timestamps);
		}
	}

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void gameplaytweaks$loadRewardTimestamps(final ValueInput input, final CallbackInfo ci) {
		Map<UUID, Long> timestamps = ((VaultRewardTimestamps) this.serverData).gameplaytweaks$rewardTimestamps();
		timestamps.clear();
		input.read(TAG_REWARD_TIMESTAMPS, TIMESTAMPS_CODEC)
			.or(() -> input.read(STANDALONE_TAG_REWARD_TIMESTAMPS, TIMESTAMPS_CODEC))
			.or(() -> input.read(LEGACY_TAG_REWARD_TIMESTAMPS, TIMESTAMPS_CODEC))
			.ifPresent(timestamps::putAll);
	}
}
