package com.dannygt97.gameplaytweaks.client.mixin;

import com.dannygt97.gameplaytweaks.client.config.GameplayTweaksConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
	private void gameplaytweaks$protectBuddingAmethystStart(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
		if (gameplaytweaks$isProtected(pos)) cir.setReturnValue(false);
	}

	@Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
	private void gameplaytweaks$protectBuddingAmethystContinue(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
		if (gameplaytweaks$isProtected(pos)) cir.setReturnValue(false);
	}

	@Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
	private void gameplaytweaks$protectBuddingAmethystDestroy(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (gameplaytweaks$isProtected(pos)) cir.setReturnValue(false);
	}

	private static boolean gameplaytweaks$isProtected(BlockPos pos) {
		Minecraft minecraft = Minecraft.getInstance();
		return GameplayTweaksConfig.isBuddingAmethystProtected()
			&& minecraft.level != null && minecraft.player != null
			&& !minecraft.player.isCreative()
			&& minecraft.level.getBlockState(pos).is(Blocks.BUDDING_AMETHYST);
	}
}
