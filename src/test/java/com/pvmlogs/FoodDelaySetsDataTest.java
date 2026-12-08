package com.pvmlogs;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** T-236: FoodDelay's sets moved to data/food.json; each is the old set ({@link FoodDelaySetsOld}). */
public class FoodDelaySetsDataTest
{
	@Test
	public void eachSetIsTheOldOne()
	{
		assertEquals("fastFoods", FoodDelaySetsOld.FAST_FOODS, GameData.idSet("food.json", "fastFoods"));
		assertEquals("foodDrinks", FoodDelaySetsOld.FOOD_DRINKS, GameData.idSet("food.json", "foodDrinks"));
	}
}
