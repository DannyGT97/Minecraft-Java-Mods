package com.dannygt97.gameplaytweaks.vault;

import java.util.UUID;

import com.dannygt97.gameplaytweaks.config.RenewableVaultsConfig;

/**
 * Decides whether a player's claim on a vault has expired.
 *
 * <p>An expired claim is never removed from vanilla's rewarded-players set: it only stops counting
 * while the check below is consulted, and only while the feature is on. The set therefore stays
 * exactly what vanilla would have saved, so removing the mod (or switching the feature off) leaves
 * every vault claimed by everyone who ever claimed it.
 *
 * <p>Like {@link VaultRewardTimestamps}, this lives outside the mixin package on purpose.
 */
public final class VaultClaims {
	private VaultClaims() {
	}

	/**
	 * @return {@code true} when the feature is on and this player's claim is old enough to count as
	 *         renewed. A claim with no timestamp (made before the feature existed, or by vanilla while
	 *         this mod was absent) counts as expired, so those players get one renewal instead of
	 *         being locked out until they claim again.
	 */
	public static boolean isExpired(final VaultRewardTimestamps data, final UUID id, final long now) {
		if (!RenewableVaultsConfig.isEnabled()) {
			return false;
		}
		Long claimedAt = data.gameplaytweaks$rewardTimestamps().get(id);
		return claimedAt == null || now - claimedAt >= RenewableVaultsConfig.getCooldownTicks();
	}
}
