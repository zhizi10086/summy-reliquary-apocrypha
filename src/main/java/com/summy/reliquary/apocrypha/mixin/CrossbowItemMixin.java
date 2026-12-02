package com.summy.reliquary.apocrypha.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.reliquary.apocrypha.effect.SacramentArrows;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CrossbowItem.class)
abstract class CrossbowItemMixin {
	// 一次放弦最多扣一次；嵌套射击结束后恢复外层状态。
	@Unique
	private static final ThreadLocal<Boolean> sra$markedInVolley = new ThreadLocal<>();

	@WrapMethod(method = "performShooting")
	private static void sra$trackVolley(Level level, LivingEntity shooter, InteractionHand hand,
			ItemStack weapon, float velocity, float inaccuracy, Operation<Void> original) {
		if (!(shooter instanceof ServerPlayer)) {
			original.call(level, shooter, hand, weapon, velocity, inaccuracy);
			return;
		}
		Boolean previous = sra$markedInVolley.get();
		sra$markedInVolley.set(false);
		try {
			original.call(level, shooter, hand, weapon, velocity, inaccuracy);
		} finally {
			if (previous == null) {
				sra$markedInVolley.remove();
			} else {
				sra$markedInVolley.set(previous);
			}
		}
	}

	@WrapOperation(method = "shootProjectile", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private static boolean sra$markFiredArrow(Level level, Entity projectile, Operation<Boolean> original) {
		boolean added = original.call(level, projectile);
		if (added && Boolean.FALSE.equals(sra$markedInVolley.get()) && SacramentArrows.markFiredArrow(projectile)) {
			sra$markedInVolley.set(true);
		}
		return added;
	}
}
