package com.summy.reliquary.apocrypha.effect;

import com.summy.reliquary.apocrypha.Apocrypha;
import com.summy.reliquary.apocrypha.config.ApocryphaConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;

/** 圣餐之矢在合格箭矢成功生成时消耗一对光羽。 */
public final class SacramentArrows {
	private static final String MARK = "ApocryphaSacrament";

	private SacramentArrows() {
	}

	/** 每次射击只处理第一支实际加入世界的合格箭矢。 */
	public static boolean markFiredArrow(Entity projectile) {
		if (!(projectile instanceof AbstractArrow arrow) || !ProjectileRules.isPlayerBowArrow(arrow)
				|| !(arrow.getOwner() instanceof ServerPlayer player) || !FeatherCharge.canConsume(player)) {
			return false;
		}
		arrow.getPersistentData().putBoolean(MARK, true);
		FeatherCharge.consumePair(player);
		if (ApocryphaConfig.logTrigger()) {
			Apocrypha.LOGGER.info("[新约] 圣餐之矢：{} 消耗 1 对光羽（剩 {} 片，伤害 +{}%）",
					player.getName().getString(), FeatherCharge.charge(player),
					ApocryphaConfig.sacramentDamageBonusPercent());
		}
		return true;
	}

	public static boolean isSacrament(DamageSource source) {
		return source != null
				&& source.getDirectEntity() instanceof AbstractArrow arrow
				&& ProjectileRules.isPlayerBowArrow(arrow)
				&& arrow.getPersistentData().getBoolean(MARK);
	}
}
