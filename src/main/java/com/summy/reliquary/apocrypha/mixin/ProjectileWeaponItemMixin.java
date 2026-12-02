package com.summy.reliquary.apocrypha.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.summy.reliquary.apocrypha.effect.SacramentArrows;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ProjectileWeaponItem.class)
abstract class ProjectileWeaponItemMixin {
	@WrapOperation(method = "shoot", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean sra$markFiredArrow(ServerLevel level, Entity projectile, Operation<Boolean> original,
			@Share("sacramentMarked") LocalBooleanRef marked) {
		boolean added = original.call(level, projectile);
		Object weapon = this;
		if (added && !marked.get() && (weapon instanceof BowItem || weapon instanceof CrossbowItem)
				&& SacramentArrows.markFiredArrow(projectile)) {
			marked.set(true);
		}
		return added;
	}
}
