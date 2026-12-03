package com.hagglehelper;

import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ShopTest
{
	@Test
	public void calculatesValuesAndProfitsAboveIntegerLimit()
	{
		Shop shop = new Shop();
		shop.name = "Test shop";
		shop.sellsAt = 100;
		shop.buysAt = 100;
		shop.changePer = 0;
		shop.defaultStocks = Map.of(1, 0);
		shop.currentStocks = Map.of(1, 0);

		assertEquals(3_000_000_000L, shop.getItemPriceBuyFrom(1, 3_000_000_000L));
		assertEquals(6_000_000_000L, shop.getRevenueSellTo(2, 1, 3_000_000_000L));
		assertEquals(4_000_000_000L,
			shop.getProfitBuyFrom(2, 1, 5_000_000_000L, 3_000_000_000L));
	}
}
