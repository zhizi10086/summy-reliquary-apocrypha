package com.summy.reliquary.apocrypha.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 通用配置，可通过 TOML 文件或 Configured 编辑。
 */
public final class ApocryphaConfig {
	public static final ForgeConfigSpec SPEC;
	private static final String TRANSLATION_PREFIX = "config.summy_reliquary_apocrypha.";

	private static final ForgeConfigSpec.BooleanValue ENABLE;
	private static final ForgeConfigSpec.BooleanValue LOG_TRIGGER;
	private static final ForgeConfigSpec.IntValue ACQUISITION_CHANCE_PERCENT;
	private static final ForgeConfigSpec.IntValue ACQUISITION_PITY_CHESTS;

	// ===== 新约 =====
	private static final ForgeConfigSpec.DoubleValue HEAL_AMOUNT;
	private static final ForgeConfigSpec.IntValue SCATTER_CHANCE_PERCENT;
	private static final ForgeConfigSpec.IntValue SCATTER_ARROW_MIN;
	private static final ForgeConfigSpec.IntValue SCATTER_ARROW_MAX;
	private static final ForgeConfigSpec.DoubleValue SCATTER_SPAWN_HEIGHT;
	private static final ForgeConfigSpec.DoubleValue SCATTER_ANGLE_MAX_DEGREES;
	private static final ForgeConfigSpec.DoubleValue SCATTER_INITIAL_SPEED;
	private static final ForgeConfigSpec.DoubleValue ARROW_DAMAGE;

	// ===== 迅羽·协约（新约系列 #2；只改写「新约」的落箭参数）=====
	private static final ForgeConfigSpec.IntValue SWIFT_CHANCE_PERCENT;
	private static final ForgeConfigSpec.IntValue SWIFT_SPEED_BONUS_PERCENT;
	private static final ForgeConfigSpec.IntValue SWIFT_DAMAGE_RATIO_PERCENT;

	// ===== 翼羽·圣餐（新约系列 #3）=====
	private static final ForgeConfigSpec.IntValue SACRAMENT_DECAY_DELAY_SECONDS;
	private static final ForgeConfigSpec.IntValue SACRAMENT_DECAY_INTERVAL_SECONDS;
	private static final ForgeConfigSpec.IntValue SACRAMENT_DAMAGE_BONUS_PERCENT;
	private static final ForgeConfigSpec.IntValue SACRAMENT_ARROW_COUNT;

	// ===== 逆羽·滞空（新约系列 #4）=====
	private static final ForgeConfigSpec.IntValue HOVER_FALLING_DAMAGE_PERCENT;
	private static final ForgeConfigSpec.IntValue HOVER_FALLING_CHANCE_PERCENT;
	private static final ForgeConfigSpec.IntValue HOVER_GLIDE_REDUCTION_PERCENT;
	private static final ForgeConfigSpec.IntValue HOVER_AIR_JUMPS;
	private static final ForgeConfigSpec.DoubleValue HOVER_AIR_JUMP_VELOCITY;

	// ===== 比翼·连携（新约系列 #5）=====
	private static final ForgeConfigSpec.IntValue PAIRED_HOLY_CHANCE_PERCENT;
	private static final ForgeConfigSpec.IntValue PAIRED_HOLY_DAMAGE_RATIO_PERCENT;

	// ===== 凋亡（恶魔线 #1：核心机制 + 堕天）=====
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_BAR_MAX;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_PUSH_PER_HIT_BASE;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_BURST_DAMAGE;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_EXTRA_DAMAGE_PERCENT;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_HEAL_REDUCTION_PERCENT;
	private static final ForgeConfigSpec.IntValue APOPTOSIS_INJURED_SECONDS;
	private static final ForgeConfigSpec.IntValue APOPTOSIS_RESISTANCE_SECONDS;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_PUSH_PER_HIT_WITH_SECOND;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_BURST_RATIO_WITH_SECOND_PERCENT;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_EXTRA_DAMAGE_PERCENT_WITH_SECOND;
	private static final ForgeConfigSpec.IntValue APOPTOSIS_WING_SECONDS;
	private static final ForgeConfigSpec.IntValue APOPTOSIS_IDLE_CLEAR_SECONDS;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_EXECUTE_THRESHOLD_PERCENT;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_EXECUTE_DAMAGE_PERCENT_OF_MAX;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_BURST_MULTIPLIER_WITH_THIRD;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_EXTRA_MULTIPLIER_WITH_THIRD;
	private static final ForgeConfigSpec.IntValue APOPTOSIS_RESISTANCE_CUT_SECONDS_WITH_FOURTH;
	private static final ForgeConfigSpec.IntValue APOPTOSIS_FEAR_SECONDS_WITH_FOURTH;
	private static final ForgeConfigSpec.BooleanValue APOPTOSIS_FEAR_AFFECTS_PLAYERS;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_BURST_PERCENT_PER_SECOND_WITH_FIFTH;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_HEAL_REDUCTION_PERCENT_WITH_FIFTH;
	private static final ForgeConfigSpec.DoubleValue APOPTOSIS_DAMAGE_TAKEN_BONUS_PERCENT_WITH_FIFTH;

	static {
		ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

		builder.comment("玩法效果与调试日志")
				.translation(TRANSLATION_PREFIX + "general").push("general");
		ENABLE = builder.comment("启用 SRA 玩法效果")
				.translation(TRANSLATION_PREFIX + "general.enable")
				.define("enable", true);
		LOG_TRIGGER = builder
				.comment("记录新约、凋亡等机制的触发与结算")
				.translation(TRANSLATION_PREFIX + "general.log_trigger")
				.define("log_trigger", false);
		builder.pop();

		builder.comment("佩戴本路线的基础饰品后，可从野外战利品箱获得其余饰品。")
				.translation(TRANSLATION_PREFIX + "acquisition").push("acquisition");
		ACQUISITION_CHANCE_PERCENT = builder
				.comment("每个合格箱子开出一件未获得饰品的概率（%）")
				.translation(TRANSLATION_PREFIX + "acquisition.subsequent_chance_percent")
				.defineInRange("subsequent_chance_percent", 15, 0, 100);
		ACQUISITION_PITY_CHESTS = builder
				.comment("连续多少个合格箱子未开出饰品后，下一个必得（0 关闭保底）")
				.translation(TRANSLATION_PREFIX + "acquisition.pity_chests")
				.defineInRange("pity_chests", 10, 0, 1000);
		builder.pop();

		builder.comment("新约系列饰品与落箭设置")
				.translation(TRANSLATION_PREFIX + "new_testament").push("new_testament");

		builder.comment("佩戴「新约」时，弓或弩射出的箭命中后会回血，并有概率触发落箭。")
				.translation(TRANSLATION_PREFIX + "new_testament.base").push("base");
		HEAL_AMOUNT = builder.comment("命中回复的生命值（点）")
				.translation(TRANSLATION_PREFIX + "new_testament.base.heal_amount")
				.defineInRange("heal_amount", 0.5D, 0.0D, 100.0D);
		SCATTER_CHANCE_PERCENT = builder.comment("落箭基础触发概率（%）")
				.translation(TRANSLATION_PREFIX + "new_testament.base.scatter_chance_percent")
				.defineInRange("scatter_chance_percent", 35, 0, 100);
		SCATTER_ARROW_MIN = builder.comment("每轮散射的最少落箭数")
				.translation(TRANSLATION_PREFIX + "new_testament.base.scatter_arrow_min")
				.defineInRange("scatter_arrow_min", 3, 1, 64);
		SCATTER_ARROW_MAX = builder.comment("每轮散射的最多落箭数。上下限填反时会交换。")
				.translation(TRANSLATION_PREFIX + "new_testament.base.scatter_arrow_max")
				.defineInRange("scatter_arrow_max", 5, 1, 64);
		SCATTER_SPAWN_HEIGHT = builder
				.comment("落箭起点高出目标顶部的距离（格）。末影龙从躯干顶部算起，遇到遮挡时可降低起点。")
				.translation(TRANSLATION_PREFIX + "new_testament.base.scatter_spawn_height")
				.defineInRange("scatter_spawn_height", 8.0D, 0.0D, 32.0D);
		SCATTER_ANGLE_MAX_DEGREES = builder
				.comment("落箭偏离竖直向下方向的最大角度（度）")
				.translation(TRANSLATION_PREFIX + "new_testament.base.scatter_angle_max_degrees")
				.defineInRange("scatter_angle_max_degrees", 25.0D, 0.0D, 90.0D);
		SCATTER_INITIAL_SPEED = builder
				.comment("落箭的初速度（格/游戏刻）")
				.translation(TRANSLATION_PREFIX + "new_testament.base.scatter_initial_speed")
				.defineInRange("scatter_initial_speed", 1.2D, 0.0D, 4.0D);
		ARROW_DAMAGE = builder
				.comment("每支落箭的固定基础伤害（点）")
				.translation(TRANSLATION_PREFIX + "new_testament.base.arrow_damage")
				.defineInRange("arrow_damage", 5.0D, 0.0D, 1000.0D);
		builder.pop();

		builder.comment("「迅羽·协约」与「新约」同戴时生效。")
				.translation(TRANSLATION_PREFIX + "new_testament.swift_feather_covenant").push("swift_feather_covenant");
		SWIFT_CHANCE_PERCENT = builder
				.comment("落箭基础触发概率（%）")
				.translation(TRANSLATION_PREFIX + "new_testament.swift_feather_covenant.chance_percent")
				.defineInRange("chance_percent", 50, 0, 100);
		SWIFT_SPEED_BONUS_PERCENT = builder
				.comment("落箭初速度加成（%）")
				.translation(TRANSLATION_PREFIX + "new_testament.swift_feather_covenant.speed_bonus_percent")
				.defineInRange("speed_bonus_percent", 50, 0, 400);
		SWIFT_DAMAGE_RATIO_PERCENT = builder
				.comment("每支落箭的基础伤害占触发箭伤害的百分比。不计「死亡之眼」加成。",
						"填 0 时使用「新约」的固定落箭伤害。")
				.translation(TRANSLATION_PREFIX + "new_testament.swift_feather_covenant.damage_ratio_percent")
				.defineInRange("damage_ratio_percent", 40, 0, 1000);
		builder.pop();

		builder.comment("「翼羽·圣餐」与「新约」同戴时，可积攒光羽并射出圣餐之矢。")
				.translation(TRANSLATION_PREFIX + "new_testament.wing_feather_sacrament").push("wing_feather_sacrament");
		SACRAMENT_DECAY_DELAY_SECONDS = builder
				.comment("获得光羽后多久开始消退（秒，0 不自动消退）")
				.translation(TRANSLATION_PREFIX + "new_testament.wing_feather_sacrament.decay_delay_seconds")
				.defineInRange("decay_delay_seconds", 10, 0, 600);
		SACRAMENT_DECAY_INTERVAL_SECONDS = builder
				.comment("光羽逐对消退的间隔（秒）")
				.translation(TRANSLATION_PREFIX + "new_testament.wing_feather_sacrament.decay_interval_seconds")
				.defineInRange("decay_interval_seconds", 2, 1, 600);
		SACRAMENT_DAMAGE_BONUS_PERCENT = builder
				.comment("圣餐之矢的伤害加成（%）")
				.translation(TRANSLATION_PREFIX + "new_testament.wing_feather_sacrament.damage_bonus_percent")
				.defineInRange("damage_bonus_percent", 30, 0, 1000);
		SACRAMENT_ARROW_COUNT = builder
				.comment("圣餐之矢的基础落箭数量（固定值）")
				.translation(TRANSLATION_PREFIX + "new_testament.wing_feather_sacrament.arrow_count")
				.defineInRange("arrow_count", 5, 1, 64);
		builder.pop();

		builder.comment("「逆羽·滞空」提供缓降和空中跳跃，下落时强化射击。")
				.translation(TRANSLATION_PREFIX + "new_testament.inverse_feather_hover").push("inverse_feather_hover");
		HOVER_FALLING_DAMAGE_PERCENT = builder
				.comment("下落时的箭矢伤害加成（%）")
				.translation(TRANSLATION_PREFIX + "new_testament.inverse_feather_hover.falling_damage_bonus_percent")
				.defineInRange("falling_damage_bonus_percent", 15, 0, 1000);
		HOVER_FALLING_CHANCE_PERCENT = builder
				.comment("下落时的落箭触发概率倍率（%，150 表示基础概率 ×1.5）")
				.translation(TRANSLATION_PREFIX + "new_testament.inverse_feather_hover.falling_chance_percent")
				.defineInRange("falling_chance_percent", 150, 0, 1000);
		HOVER_GLIDE_REDUCTION_PERCENT = builder
				.comment("按住潜行键时，下落速度和有效坠落距离的缩减比例（%）")
				.translation(TRANSLATION_PREFIX + "new_testament.inverse_feather_hover.glide_reduction_percent")
				.defineInRange("glide_reduction_percent", 75, 0, 100);
		HOVER_AIR_JUMPS = builder
				.comment("每次离地可额外跳跃的次数")
				.translation(TRANSLATION_PREFIX + "new_testament.inverse_feather_hover.air_jumps")
				.defineInRange("air_jumps", 1, 0, 8);
		HOVER_AIR_JUMP_VELOCITY = builder
				.comment("空中跳跃的向上初速度（格/游戏刻）")
				.translation(TRANSLATION_PREFIX + "new_testament.inverse_feather_hover.air_jump_velocity")
				.defineInRange("air_jump_velocity", 0.5D, 0.0D, 4.0D);
		builder.pop();

		builder.comment("「比翼·连携」可触发圣光矢，与「新约」同戴时还能联动落箭。")
				.translation(TRANSLATION_PREFIX + "new_testament.paired_wings").push("paired_wings");
		PAIRED_HOLY_CHANCE_PERCENT = builder
				.comment("箭矢命中后独立触发圣光矢的概率（%）")
				.translation(TRANSLATION_PREFIX + "new_testament.paired_wings.holy_arrow_chance_percent")
				.defineInRange("holy_arrow_chance_percent", 20, 0, 100);
		PAIRED_HOLY_DAMAGE_RATIO_PERCENT = builder
				.comment("圣光矢伤害占触发箭伤害的百分比。不计「死亡之眼」加成。")
				.translation(TRANSLATION_PREFIX + "new_testament.paired_wings.holy_arrow_damage_ratio_percent")
				.defineInRange("holy_arrow_damage_ratio_percent", 100, 0, 1000);
		builder.pop();
		builder.pop();

		builder.comment("凋亡系列饰品与损伤设置")
				.translation(TRANSLATION_PREFIX + "apoptosis").push("apoptosis");

		builder.comment("佩戴「堕天」时，近战命中可积累凋亡损伤。积满后引发损伤爆发。")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_heaven").push("fallen_heaven");
		APOPTOSIS_BAR_MAX = builder
				.comment("触发损伤爆发所需的损伤点数")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_heaven.bar_max")
				.defineInRange("bar_max", 100.0D, 1.0D, 10000.0D);
		APOPTOSIS_PUSH_PER_HIT_BASE = builder
				.comment("每次有效近战命中积累的损伤点数")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_heaven.push_per_hit_base")
				.defineInRange("push_per_hit_base", 16.67D, 0.01D, 10000.0D);
		APOPTOSIS_BURST_DAMAGE = builder
				.comment("损伤爆发的基础元素伤害（点）")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_heaven.burst_damage")
				.defineInRange("burst_damage", 30.0D, 0.0D, 10000.0D);
		APOPTOSIS_EXTRA_DAMAGE_PERCENT = builder
				.comment("损伤状态下的元素附伤（%，按该次伤害计算）")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_heaven.extra_damage_percent")
				.defineInRange("extra_damage_percent", 10.0D, 0.0D, 1000.0D);
		APOPTOSIS_HEAL_REDUCTION_PERCENT = builder
				.comment("损伤状态下的治疗削减（%）")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_heaven.heal_reduction_percent")
				.defineInRange("heal_reduction_percent", 50.0D, 0.0D, 100.0D);
		APOPTOSIS_INJURED_SECONDS = builder
				.comment("损伤状态持续时间（秒）")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_heaven.injured_seconds")
				.defineInRange("injured_seconds", 5, 1, 600);
		APOPTOSIS_RESISTANCE_SECONDS = builder
				.comment("损伤状态结束后的抵抗时间（秒）")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_heaven.resistance_seconds")
				.defineInRange("resistance_seconds", 5, 0, 600);
		APOPTOSIS_IDLE_CLEAR_SECONDS = builder
				.comment("损伤进度清空前的等待时间（秒，从最后一次积累损伤起算，0 关闭清空）")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_heaven.idle_clear_seconds")
				.defineInRange("idle_clear_seconds", 30, 0, 3600);
		builder.pop();

		builder
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_plume").push("fallen_plume");
		APOPTOSIS_PUSH_PER_HIT_WITH_SECOND = builder
				.comment("同戴「坠羽」时，每次有效近战命中积累的损伤点数")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_plume.push_per_hit_with_second")
				.defineInRange("push_per_hit_with_second", 25.00D, 0.01D, 10000.0D);
		APOPTOSIS_BURST_RATIO_WITH_SECOND_PERCENT = builder
				.comment("同戴「坠羽」时，爆发伤害按本轮积累损伤的命中伤害总和计算（%）。")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_plume.burst_ratio_with_second_percent")
				.defineInRange("burst_ratio_with_second_percent", 60.0D, 0.0D, 1000.0D);
		APOPTOSIS_EXTRA_DAMAGE_PERCENT_WITH_SECOND = builder
				.comment("同戴「坠羽」时，损伤状态下的元素附伤（%，按该次伤害计算）")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_plume.extra_damage_percent_with_second")
				.defineInRange("extra_damage_percent_with_second", 20.0D, 0.0D, 1000.0D);
		APOPTOSIS_WING_SECONDS = builder
				.comment("同戴「坠羽」引爆后，翅膀的持续时间（秒）")
				.translation(TRANSLATION_PREFIX + "apoptosis.fallen_plume.wing_seconds")
				.defineInRange("wing_seconds", 5, 0, 600);
		builder.pop();

		builder
				.translation(TRANSLATION_PREFIX + "apoptosis.scourged_heart").push("scourged_heart");
		APOPTOSIS_EXECUTE_THRESHOLD_PERCENT = builder
				.comment("「笞心」斩杀的生命值阈值（%，按目标最大生命值计算）。以本次受伤后的生命值判定。")
				.translation(TRANSLATION_PREFIX + "apoptosis.scourged_heart.execute_threshold_percent")
				.defineInRange("execute_threshold_percent", 15.0D, 0.0D, 100.0D);
		APOPTOSIS_EXECUTE_DAMAGE_PERCENT_OF_MAX = builder
				.comment("「笞心」斩杀的元素伤害（%，按目标最大生命值计算）")
				.translation(TRANSLATION_PREFIX + "apoptosis.scourged_heart.execute_damage_percent_of_max")
				.defineInRange("execute_damage_percent_of_max", 100.0D, 0.0D, 1000.0D);
		APOPTOSIS_BURST_MULTIPLIER_WITH_THIRD = builder
				.comment("同戴「笞心」引爆时的爆发伤害倍率")
				.translation(TRANSLATION_PREFIX + "apoptosis.scourged_heart.burst_multiplier_with_third")
				.defineInRange("burst_multiplier_with_third", 1.5D, 0.0D, 10.0D);
		APOPTOSIS_EXTRA_MULTIPLIER_WITH_THIRD = builder
				.comment("同戴「笞心」引爆后，元素附伤的倍率")
				.translation(TRANSLATION_PREFIX + "apoptosis.scourged_heart.extra_multiplier_with_third")
				.defineInRange("extra_multiplier_with_third", 1.5D, 0.0D, 10.0D);
		builder.pop();

		builder
				.translation(TRANSLATION_PREFIX + "apoptosis.withered_brush").push("withered_brush");
		APOPTOSIS_RESISTANCE_CUT_SECONDS_WITH_FOURTH = builder
				.comment("「枯笔」近战命中时缩短的损伤抵抗时间（秒）")
				.translation(TRANSLATION_PREFIX + "apoptosis.withered_brush.resistance_cut_seconds_with_fourth")
				.defineInRange("resistance_cut_seconds_with_fourth", 1, 0, 100);
		APOPTOSIS_FEAR_SECONDS_WITH_FOURTH = builder
				.comment("同戴「枯笔」引爆后的恐惧时间（秒）")
				.translation(TRANSLATION_PREFIX + "apoptosis.withered_brush.fear_seconds_with_fourth")
				.defineInRange("fear_seconds_with_fourth", 1, 0, 600);
		APOPTOSIS_FEAR_AFFECTS_PLAYERS = builder
				.comment("允许恐惧影响玩家")
				.translation(TRANSLATION_PREFIX + "apoptosis.withered_brush.fear_affects_players")
				.define("fear_affects_players", false);
		builder.pop();

		builder
				.translation(TRANSLATION_PREFIX + "apoptosis.final_song").push("final_song");
		APOPTOSIS_BURST_PERCENT_PER_SECOND_WITH_FIFTH = builder
				.comment("同戴「终歌」引爆后，每秒的元素伤害占本次爆发伤害的百分比")
				.translation(TRANSLATION_PREFIX + "apoptosis.final_song.burst_percent_per_second_with_fifth")
				.defineInRange("burst_percent_per_second_with_fifth", 25.0D, 0.0D, 100.0D);
		APOPTOSIS_HEAL_REDUCTION_PERCENT_WITH_FIFTH = builder
				.comment("同戴「终歌」引爆后，损伤状态下的治疗削减（%）")
				.translation(TRANSLATION_PREFIX + "apoptosis.final_song.heal_reduction_percent_with_fifth")
				.defineInRange("heal_reduction_percent_with_fifth", 95.0D, 0.0D, 100.0D);
		APOPTOSIS_DAMAGE_TAKEN_BONUS_PERCENT_WITH_FIFTH = builder
				.comment("同戴「终歌」引爆后，损伤状态下的受伤增幅（%）。凋亡元素伤害除外。")
				.translation(TRANSLATION_PREFIX + "apoptosis.final_song.damage_taken_bonus_percent_with_fifth")
				.defineInRange("damage_taken_bonus_percent_with_fifth", 30.0D, 0.0D, 1000.0D);
		builder.pop();
		builder.pop();

		SPEC = builder.build();
	}

	private ApocryphaConfig() {
	}

	/** 总开关 */
	public static boolean enable() {
		return ENABLE.get();
	}

	/** 佩戴基础件后，每个合格野箱出货的概率（%） */
	public static int acquisitionChancePercent() {
		return ACQUISITION_CHANCE_PERCENT.get();
	}

	/** 连续失败多少箱后保底；0 = 关闭 */
	public static int acquisitionPityChests() {
		return ACQUISITION_PITY_CHESTS.get();
	}

	public static double healAmount() {
		return HEAL_AMOUNT.get();
	}

	public static int scatterChancePercent() {
		return SCATTER_CHANCE_PERCENT.get();
	}

	public static int scatterArrowMin() {
		return SCATTER_ARROW_MIN.get();
	}

	public static int scatterArrowMax() {
		return SCATTER_ARROW_MAX.get();
	}

	public static double scatterSpawnHeight() {
		return SCATTER_SPAWN_HEIGHT.get();
	}

	public static double scatterAngleMaxDegrees() {
		return SCATTER_ANGLE_MAX_DEGREES.get();
	}

	public static double scatterInitialSpeed() {
		return SCATTER_INITIAL_SPEED.get();
	}

	public static double arrowDamage() {
		return ARROW_DAMAGE.get();
	}

	/** 调试日志开关 */
	public static boolean logTrigger() {
		return LOG_TRIGGER.get();
	}

	// ===== 迅羽·协约 =====

	/** 迅羽档的落箭触发概率（替换基础值） */
	public static int swiftChancePercent() {
		return SWIFT_CHANCE_PERCENT.get();
	}

	/** 迅羽档的落箭初速加成（百分比） */
	public static int swiftSpeedBonusPercent() {
		return SWIFT_SPEED_BONUS_PERCENT.get();
	}

	/** 迅羽档的落箭伤害系数（触发之箭金额的百分比，钉住不吃乘区） */
	public static int swiftDamageRatioPercent() {
		return SWIFT_DAMAGE_RATIO_PERCENT.get();
	}

	// ===== 翼羽·圣餐 =====

	/** 脱战多久开始熄灭光羽（秒） */
	public static int sacramentDecayDelaySeconds() {
		return SACRAMENT_DECAY_DELAY_SECONDS.get();
	}

	/** 熄灭节奏：每隔多少秒熄 1 对 */
	public static int sacramentDecayIntervalSeconds() {
		return SACRAMENT_DECAY_INTERVAL_SECONDS.get();
	}

	/** 圣餐之矢的伤害加成（百分比） */
	public static int sacramentDamageBonusPercent() {
		return SACRAMENT_DAMAGE_BONUS_PERCENT.get();
	}

	/** 圣餐之矢的落箭数量（固定值） */
	public static int sacramentArrowCount() {
		return SACRAMENT_ARROW_COUNT.get();
	}

	// ===== 逆羽·滞空 =====

	/** 下落状态下的箭矢伤害加成（百分比） */
	public static int hoverFallingDamageBonusPercent() {
		return HOVER_FALLING_DAMAGE_PERCENT.get();
	}

	/** 下落状态下的触发概率倍率（百分比，150 = ×1.5） */
	public static int hoverFallingChancePercent() {
		return HOVER_FALLING_CHANCE_PERCENT.get();
	}

	/** 缓降的折减比例（百分比：75 = 下落速度与坠落高度只按 25% 计） */
	public static int hoverGlideReductionPercent() {
		return HOVER_GLIDE_REDUCTION_PERCENT.get();
	}

	/** 每段离地可用的额外跳跃次数 */
	public static int hoverAirJumps() {
		return HOVER_AIR_JUMPS.get();
	}

	/** 空中额外跳跃的向上初速（格/tick） */
	public static double hoverAirJumpVelocity() {
		return HOVER_AIR_JUMP_VELOCITY.get();
	}

	// ===== 比翼·连携 =====

	/** 追加穿透圣光矢的概率（百分比） */
	public static int holyArrowChancePercent() {
		return PAIRED_HOLY_CHANCE_PERCENT.get();
	}

	/** 圣光矢的伤害比例（百分比，相对触发之箭「各类倍率后」的金额） */
	public static int holyArrowDamageRatioPercent() {
		return PAIRED_HOLY_DAMAGE_RATIO_PERCENT.get();
	}

	// ===== 凋亡（恶魔线 #1） =====

	/** 凋亡损伤条的总点数 */
	public static double apoptosisBarMax() {
		return APOPTOSIS_BAR_MAX.get();
	}

	/** 基础档每次可信近战推进的损伤点数 */
	public static double apoptosisPushPerHitBase() {
		return APOPTOSIS_PUSH_PER_HIT_BASE.get();
	}

	/** 损伤爆发的元素伤害 */
	public static double apoptosisBurstDamage() {
		return APOPTOSIS_BURST_DAMAGE.get();
	}

	/** 损伤状态期间附加的元素伤害（百分比） */
	public static double apoptosisExtraDamagePercent() {
		return APOPTOSIS_EXTRA_DAMAGE_PERCENT.get();
	}

	/** 损伤状态期间的治疗削减（百分比） */
	public static double apoptosisHealReductionPercent() {
		return APOPTOSIS_HEAL_REDUCTION_PERCENT.get();
	}

	/** 损伤状态持续秒数 */
	public static int apoptosisInjuredSeconds() {
		return APOPTOSIS_INJURED_SECONDS.get();
	}

	/** 损伤抵抗持续秒数 */
	public static int apoptosisResistanceSeconds() {
		return APOPTOSIS_RESISTANCE_SECONDS.get();
	}

	/** 同时佩戴「堕天」与「坠羽」时每次可信近战推进的损伤点数 */
	public static double apoptosisPushPerHitWithSecond() {
		return APOPTOSIS_PUSH_PER_HIT_WITH_SECOND.get();
	}

	/** 佩戴「坠羽」时爆条伤害的比例（%，乘以本轮推条伤害之和） */
	public static double apoptosisBurstRatioWithSecondPercent() {
		return APOPTOSIS_BURST_RATIO_WITH_SECOND_PERCENT.get();
	}

	/** 佩戴「坠羽」时损伤状态的附加伤害比例（%） */
	public static double apoptosisExtraDamagePercentWithSecond() {
		return APOPTOSIS_EXTRA_DAMAGE_PERCENT_WITH_SECOND.get();
	}

	/** 「坠羽」爆条时翅膀的持续秒数 */
	public static int apoptosisWingSeconds() {
		return APOPTOSIS_WING_SECONDS.get();
	}

	/** 连续多少秒没有被推过条就清空凋亡损伤进度（0 = 关闭） */
	public static int apoptosisIdleClearSeconds() {
		return APOPTOSIS_IDLE_CLEAR_SECONDS.get();
	}

	/** 「笞心」斩杀的血量阈值（%） */
	public static double apoptosisExecuteThresholdPercent() {
		return APOPTOSIS_EXECUTE_THRESHOLD_PERCENT.get();
	}

	/** 斩杀伤害占目标最大生命的比例（%） */
	public static double apoptosisExecuteDamagePercentOfMax() {
		return APOPTOSIS_EXECUTE_DAMAGE_PERCENT_OF_MAX.get();
	}

	/** 佩戴「笞心」时最终爆条伤害的乘数 */
	public static double apoptosisBurstMultiplierWithThird() {
		return APOPTOSIS_BURST_MULTIPLIER_WITH_THIRD.get();
	}

	/** 佩戴「笞心」时附加伤害比例的乘数 */
	public static double apoptosisExtraMultiplierWithThird() {
		return APOPTOSIS_EXTRA_MULTIPLIER_WITH_THIRD.get();
	}

	/** 佩戴「枯笔」时每次近战直击削减的抵抗秒数 */
	public static int apoptosisResistanceCutSecondsWithFourth() {
		return APOPTOSIS_RESISTANCE_CUT_SECONDS_WITH_FOURTH.get();
	}

	/** 佩戴「枯笔」引爆时目标的恐惧持续秒数 */
	public static int apoptosisFearSecondsWithFourth() {
		return APOPTOSIS_FEAR_SECONDS_WITH_FOURTH.get();
	}

	/** 恐惧是否也对玩家生效 */
	public static boolean apoptosisFearAffectsPlayers() {
		return APOPTOSIS_FEAR_AFFECTS_PLAYERS.get();
	}

	/** 运行时切换「恐惧是否对玩家生效」（指令用），并立刻写回配置文件 */
	public static void setApoptosisFearAffectsPlayers(boolean value) {
		APOPTOSIS_FEAR_AFFECTS_PLAYERS.set(value);
		SPEC.save();
	}

	/** 佩戴「终歌」时每秒结算的爆伤比例（%） */
	public static double apoptosisBurstPercentPerSecondWithFifth() {
		return APOPTOSIS_BURST_PERCENT_PER_SECOND_WITH_FIFTH.get();
	}

	/** 佩戴「终歌」时损伤状态的减疗比例（%） */
	public static double apoptosisHealReductionPercentWithFifth() {
		return APOPTOSIS_HEAL_REDUCTION_PERCENT_WITH_FIFTH.get();
	}

	/** 佩戴「终歌」时损伤状态目标的受伤加成（%） */
	public static double apoptosisDamageTakenBonusPercentWithFifth() {
		return APOPTOSIS_DAMAGE_TAKEN_BONUS_PERCENT_WITH_FIFTH.get();
	}

	// ===== 真实客户端自检：只在 -Pdevcheck 下临时修改内存值，不写回配置文件 =====

	public static void setSwiftDamageRatioForTest(int value) {
		if (Boolean.getBoolean("summy_apocrypha.devcheck")) {
			SWIFT_DAMAGE_RATIO_PERCENT.set(value);
		}
	}

	public static void setEnableForTest(boolean value) {
		if (Boolean.getBoolean("summy_apocrypha.devcheck")) {
			ENABLE.set(value);
		}
	}

	public static void setFearAffectsPlayersForTest(boolean value) {
		if (Boolean.getBoolean("summy_apocrypha.devcheck")) {
			APOPTOSIS_FEAR_AFFECTS_PLAYERS.set(value);
		}
	}
}
