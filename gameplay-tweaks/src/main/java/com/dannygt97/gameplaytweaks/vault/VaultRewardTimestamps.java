package com.dannygt97.gameplaytweaks.vault;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Duck interface exposing (a) the per-player reward-claim timestamps that {@code VaultServerDataMixin}
 * adds - vanilla's own {@code VaultServerData} only tracks a flat "already rewarded" {@code Set<UUID>}
 * with no timing info - and (b) that same rewarded-players set itself, which vanilla exposes only
 * package-privately.
 *
 * <p>Deliberately NOT in the mixin package: Sponge Mixin forbids any class inside a declared mixin
 * package from being loaded or referenced by ordinary code, and this interface is referenced through
 * casts of {@code VaultServerData} instances. Putting it there crashes at bootstrap with an opaque
 * {@code IllegalClassLoadError}.
 */
public interface VaultRewardTimestamps {
	Map<UUID, Long> gameplaytweaks$rewardTimestamps();

	Set<UUID> gameplaytweaks$rewardedPlayers();
}
