package com.dannygt97.gameplaytweaks.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.dannygt97.gameplaytweaks.config.RenewableVaultsConfig;
import com.dannygt97.gameplaytweaks.vault.VaultClaims;
import com.dannygt97.gameplaytweaks.vault.VaultRewardTimestamps;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.vault.VaultConfig;
import net.minecraft.world.level.block.entity.vault.VaultServerData;
import net.minecraft.world.level.block.entity.vault.VaultSharedData;

import org.spongepowered.asm.mixin.Mixin;

// The vault's own activation scan - deciding whether to go ACTIVE for a nearby player, driven by
// VaultState.tickAndGetNext -> updateStateForConnectedPlayers every ~20 ticks - filters nearby
// players through a private lambda that reads VaultServerData.getRewardedPlayers().contains(uuid)
// directly. It never calls hasRewardedPlayer(Player), so the check VaultServerDataMixin installs
// there is invisible to this path: a lone player whose claim already expired would still never see
// the vault re-activate, since nothing else re-triggers this scan. This method is the one link in
// that call chain that actually has both a ServerLevel (for game time) and the VaultServerData
// together.
//
// The expired entries are hidden from the set only for the duration of the call and put back, in
// their original order, afterwards - even if the scan throws - so the stored set (and therefore
// what is saved to the world) is never changed by a renewal.
@Mixin(VaultSharedData.class)
public abstract class VaultSharedDataMixin {
	@WrapMethod(method = "updateConnectedPlayersWithinRange")
	private void gameplaytweaks$hideExpiredClaims(
		final ServerLevel level, final BlockPos pos, final VaultServerData serverData, final VaultConfig config, final double range, final Operation<Void> original
	) {
		if (!RenewableVaultsConfig.isEnabled()) {
			original.call(level, pos, serverData, config, range);
			return;
		}
		VaultRewardTimestamps data = (VaultRewardTimestamps) serverData;
		Set<UUID> rewarded = data.gameplaytweaks$rewardedPlayers();
		List<UUID> snapshot = new ArrayList<>(rewarded);
		long now = level.getGameTime();
		if (!rewarded.removeIf(id -> VaultClaims.isExpired(data, id, now))) {
			original.call(level, pos, serverData, config, range);
			return;
		}
		try {
			original.call(level, pos, serverData, config, range);
		} finally {
			rewarded.clear();
			rewarded.addAll(snapshot);
		}
	}
}
