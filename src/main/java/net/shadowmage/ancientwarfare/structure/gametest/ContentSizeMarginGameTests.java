package net.shadowmage.ancientwarfare.structure.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.shadowmage.ancientwarfare.structure.config.AWStructureStatics;
import net.shadowmage.ancientwarfare.structure.registry.ContentMap;
import net.shadowmage.ancientwarfare.structure.util.ContentEntities;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;

/*
 * A creature stand-in may be up to content_size_margin blocks (default 0.2) wider or taller than the old
 * creature; 0 is the old strict check. An old 0.6 x 1.8 creature: a stand-in 0.15 taller is refused at 0 and taken at
 * 0.2, one 0.3 taller is refused at 0.2. The setting and the size check are reached by name, so the test runs (and
 * fails) on code that has no margin.
 */
@GameTestHolder(AncientWarfare.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContentSizeMarginGameTests {
	private static final String TEMPLATE = "automation_empty";

	private static ContentMap.Member member(String id, double width, double height) {
		return new ContentMap.Member(id, 1, Set.of(), new ContentMap.EntityFacts("hostile", 5, width, height), "");
	}

	@GameTest(templateNamespace = AncientWarfare.MOD_ID, template = TEMPLATE, batch = "content_size_margin")
	public static void sizeMarginLetsSlightlyLargerStandInsIn(GameTestHelper helper) {
		ContentMap.EntityFacts old = new ContentMap.EntityFacts("hostile", 5, 0.6, 1.8);
		ContentMap.Member taller015 = member("aw_test:taller_015", 0.6, 1.95);
		ContentMap.Member taller03 = member("aw_test:taller_03", 0.6, 2.1);
		Field marginField;
		Method refusal;
		try {
			marginField = AWStructureStatics.class.getField("contentSizeMargin");
			refusal = ContentEntities.class.getDeclaredMethod("refusal", ContentMap.Member.class, ContentMap.EntityFacts.class);
			refusal.setAccessible(true);
		}
		catch (ReflectiveOperationException e) {
			helper.fail("no content_size_margin setting or size check: " + e);
			return;
		}
		Object strict015;
		Object default015;
		Object default03;
		double defaultMargin;
		try {
			defaultMargin = marginField.getDouble(null);
			try {
				marginField.setDouble(null, 0.0);
				strict015 = refusal.invoke(null, taller015, old);
				marginField.setDouble(null, 0.2);
				default015 = refusal.invoke(null, taller015, old);
				default03 = refusal.invoke(null, taller03, old);
			}
			finally {
				marginField.setDouble(null, defaultMargin);
			}
		}
		catch (ReflectiveOperationException e) {
			helper.fail("size check failed: " + e);
			return;
		}
		helper.assertTrue(Math.abs(defaultMargin - 0.2) < 1e-9, "content_size_margin default " + defaultMargin + ", want 0.2");
		helper.assertTrue(strict015 != null && strict015.toString().startsWith("size"), "at 0 a stand-in 0.15 taller is taken: " + strict015);
		helper.assertTrue(default015 == null, "at 0.2 a stand-in 0.15 taller is refused: " + default015);
		helper.assertTrue(default03 != null && default03.toString().startsWith("size"), "at 0.2 a stand-in 0.3 taller is taken: " + default03);
		helper.succeed();
	}
}
