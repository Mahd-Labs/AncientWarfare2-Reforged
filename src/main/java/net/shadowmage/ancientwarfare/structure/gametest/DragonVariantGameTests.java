package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.template.plugin.defaultplugins.entityrules.TemplateRuleEntity;

/*
 * A 1.12 Ice and Fire dragon of a template placed under its Community Edition id keeps its colour: the 1.12 int
 * "Variant" becomes CE's colour name (CE reads a string; an int read as "" before). The test server has no Ice and
 * Fire: the data handed to the entity is checked, not a dragon.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class DragonVariantGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static void check(GameTestHelper helper, boolean condition, String message) {
		if (!condition) {
			helper.fail(message);
		}
	}

	private static TemplateRuleEntity<?> rule(String mobId, String data) {
		TemplateRuleEntity<?> rule = new TemplateRuleEntity<>();
		try {
			rule.parseRule(TagParser.parseTag("{mobID:\"" + mobId + "\",entityData:" + data + "}"));
		}
		catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException(data, e);
		}
		return rule;
	}

	private static String variant(TemplateRuleEntity<?> rule, String placedId) {
		CompoundTag data = rule.placementData(ResourceLocation.parse(placedId), BlockPos.ZERO, 0);
		return data.contains("Variant", Tag.TAG_STRING) ? data.getString("Variant") : "int " + data.getInt("Variant");
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "dragon_variant")
	public static void mappedDragonKeepsItsColour(GameTestHelper helper) {
		TemplateRuleEntity<?> bronze = rule("iceandfire:firedragon", "{Variant:2,ModelDead:1b,DeathStage:9}");
		TemplateRuleEntity<?> silver = rule("iceandfire:icedragon", "{Variant:3}");
		TemplateRuleEntity<?> red = rule("iceandfire:firedragon", "{Variant:0}");
		TemplateRuleEntity<?> odd = rule("iceandfire:firedragon", "{Variant:7}");
		check(helper, variant(bronze, "iceandfire:fire_dragon").equals("bronze"), "fire 2: " + variant(bronze, "iceandfire:fire_dragon"));
		check(helper, variant(silver, "iceandfire:ice_dragon").equals("silver"), "ice 3: " + variant(silver, "iceandfire:ice_dragon"));
		check(helper, variant(red, "iceandfire:fire_dragon").equals("red"), "fire 0: " + variant(red, "iceandfire:fire_dragon"));
		check(helper, variant(odd, "iceandfire:fire_dragon").equals("red"), "fire 7 (CE: default) : " + variant(odd, "iceandfire:fire_dragon"));
		CompoundTag placed = bronze.placementData(ResourceLocation.parse("iceandfire:fire_dragon"), BlockPos.ZERO, 0);
		check(helper, placed.getBoolean("ModelDead") && placed.getInt("DeathStage") == 9, "corpse data changed: " + placed);
		check(helper, bronze.getStoredEntityData().contains("Variant", Tag.TAG_INT), "the rule's own data changed: " + bronze.getStoredEntityData());
		//another mob's int Variant is not touched
		TemplateRuleEntity<?> horse = rule("aw_test:old_horse", "{Variant:2}");
		check(helper, variant(horse, "minecraft:horse").equals("int 2"), "horse: " + variant(horse, "minecraft:horse"));
		helper.succeed();
	}
}
