package com.dannygt97.gameplaytweaks.mixin;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.dannygt97.gameplaytweaks.vault.VaultClaims;
import com.dannygt97.gameplaytweaks.vault.VaultRewardTimestamps;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.vault.VaultServerData;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Vanilla's VaultServerData tracks only a flat Set<UUID> of "already rewarded" players, with no
// timestamp - so a claim can never expire on its own. Stamps the current game time here whenever
// a player is added to that set, so the check below can later decide when a claim is old enough to
// count as renewed. Persisted by VaultBlockEntityMixin alongside the vault's own NBT.
//
// The vanilla set itself is never edited to express a renewal: an expired claim stays in it, it is
// just not honoured while the feature is on. That is what makes uninstalling the mod safe - the
// world then holds exactly what vanilla wrote, so everyone who ever claimed a vault is still marked
// as having claimed it, whether or not they had used their renewal yet.
//
// The stamp is recorded even while the feature is switched off, so a claim made in the meantime is
// timed correctly if it is switched on again. It never changes what vanilla stores or decides.
@Mixin(VaultServerData.class)
public abstract class VaultServerDataMixin implements VaultRewardTimestamps {
	@Unique
	private final Map<UUID, Long> gameplaytweaks$rewardTimestamps = new HashMap<>();

	@Override
	@Unique
	public Map<UUID, Long> gameplaytweaks$rewardTimestamps() {
		return this.gameplaytweaks$rewardTimestamps;
	}

	// A renewed player is already in the set, and re-adding an existing member does not move it in
	// the insertion-ordered set. Vanilla's 128-entry cap evicts from the front, so without this the
	// player who just claimed again would be the next one dropped. Moving them to the back makes the
	// cap evict the oldest claim instead, which is what the cap means in vanilla too.
	@Inject(method = "addToRewardedPlayers", at = @At("HEAD"))
	private void gameplaytweaks$moveClaimerToBack(final Player player, final CallbackInfo ci) {
		Set<UUID> rewarded = this.gameplaytweaks$rewardedPlayers();
		UUID id = player.getUUID();
		if (rewarded.remove(id)) {
			rewarded.add(id);
		}
	}

	@Inject(method = "addToRewardedPlayers", at = @At("TAIL"))
	private void gameplaytweaks$stampRewardTime(final Player player, final CallbackInfo ci) {
		this.gameplaytweaks$rewardTimestamps.put(player.getUUID(), player.level().getGameTime());
	}

	// getRewardedPlayers() exists on VaultServerData but with package-private access, unreachable
	// from this mod's package - this accessor reaches the same backing field directly instead.
	@Accessor("rewardedPlayers")
	@Override
	public abstract Set<UUID> gameplaytweaks$rewardedPlayers();

	// hasRewardedPlayer is what the key-insert attempt (VaultBlockEntity.Server.tryInsertKey) asks
	// before accepting a key. Answering "no" for an expired claim lets the key through without
	// touching the stored set. The vault's activation scan reads the set through a different path -
	// see VaultSharedDataMixin.
	@Inject(method = "hasRewardedPlayer", at = @At("HEAD"), cancellable = true)
	private void gameplaytweaks$ignoreExpiredClaim(final Player player, final CallbackInfoReturnable<Boolean> cir) {
		UUID id = player.getUUID();
		if (this.gameplaytweaks$rewardedPlayers().contains(id) && VaultClaims.isExpired(this, id, player.level().getGameTime())) {
			cir.setReturnValue(false);
		}
	}
}
