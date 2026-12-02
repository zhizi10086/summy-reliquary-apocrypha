package com.summy.reliquary.apocrypha.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.summy.reliquary.apocrypha.effect.SacramentArrows;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BowItem.class)
abstract class BowItemMixin {
	@WrapOperation(method = "releaseUsing", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean sra$markFiredArrow(Level level, Entity projectile, Operation<Boolean> original) {
		boolean added = original.call(level, projectile);
		if (added) {
			SacramentArrows.markFiredArrow(projectile);
		}
		return added;
	}
}
