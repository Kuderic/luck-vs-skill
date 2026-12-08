package com.pvmlogs;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.gameval.ItemID;

/** T-236: FoodDelay's sets as they were before they moved to data/food.json, kept to pin the JSON. */
final class FoodDelaySetsOld
{
	static final Set<Integer> FAST_FOODS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		ItemID.TBWT_COOKED_KARAMBWAN, ItemID.BR_TBWT_COOKED_KARAMBWAN, ItemID.BLIGHTED_KARAMBWAN,
		ItemID.HALIBUT,
		// Crystal and corrupted paddlefish; the Gauntlet's plain paddlefish (GAUNTLET_FOOD) is a normal food.
		ItemID.GAUNTLET_COMBO_FOOD, ItemID.GAUNTLET_COMBO_FOOD_HM,
		ItemID.TOADS_LEGS,
		ItemID.TOAD_CRUNCHIES, ItemID.PREMADE_TOAD_CRUNCHIES, ItemID.ALUFT_TOAD_CRUNCHIES,
		ItemID.SPICY_CRUNCHIES, ItemID.PREMADE_SPICY_CRUNCHIES, ItemID.ALUFT_SPICY_CRUNCHIES,
		ItemID.WORM_CRUNCHIES, ItemID.PREMADE_WORM_CRUNCHIES, ItemID.ALUFT_WORM_CRUNCHIES,
		ItemID.CHOCCHIP_CRUNCHIES, ItemID.PREMADE_CHOCCHIP_CRUNCHIES, ItemID.ALUFT_CHOCCHIP_CRUNCHIES,
		ItemID.FRUIT_BATTA, ItemID.PREMADE_FRUIT_BATTA,
		ItemID.TOAD_BATTA, ItemID.PREMADE_TOAD_BATTA, ItemID.ALUFT_TOAD_BATTA,
		ItemID.WORM_BATTA, ItemID.PREMADE_WORM_BATTA,
		ItemID.VEGETABLE_BATTA, ItemID.PREMADE_VEGETABLE_BATTA, ItemID.ALUFT_VEGETABLE_BATTA,
		ItemID.CHEESE_TOM_BATTA, ItemID.PREMADE_CHEESE_TOM_BATTA, ItemID.ALUFT_CHEESE_TOM_BATTA,
		ItemID.WORM_HOLE, ItemID.PREMADE_WORM_HOLE,
		ItemID.VEG_BALL, ItemID.PREMADE_VEG_BALL,
		ItemID.CHOCOLATE_BOMB, ItemID.PREMADE_CHOCOLATE_BOMB,
		ItemID.TANGLED_TOADS_LEGS, ItemID.PREMADE_TANGLED_TOADS_LEGS)));

	static final Set<Integer> FOOD_DRINKS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		ItemID.JUG_WINE, ItemID.HALF_FULL_WINE_JUG, ItemID.JUG_BAD_WINE)));

	private FoodDelaySetsOld()
	{
	}
}
