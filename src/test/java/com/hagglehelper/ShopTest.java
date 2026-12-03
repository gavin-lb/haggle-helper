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

	@Test
	public void calculatesTradeRevenueFromPreTransactionStock()
	{
		Shop shop = new Shop();
		shop.buysAt = 70;
		shop.sellsAt = 100;
		shop.changePer = 2.0f;
		shop.defaultStocks = Map.of(1692, 3, 1, 3);

		assertEquals(238, shop.getRevenueForInventoryDelta(-1, 1692, 350, 4));
		assertEquals(-100, shop.getRevenueForInventoryDelta(1, 1, 100, 3));
	}

	@Test
	public void calculatesRevenueDifferenceWhenStockChangesDuringTrade()
	{
		Shop shop = new Shop();
		shop.buysAt = 70;
		shop.changePer = 2.0f;
		shop.defaultStocks = Map.of(1643, 3);

		assertEquals(4159, shop.getRevenueForInventoryDelta(-2, 1643, 3525, 8));
		assertEquals(4018, shop.getRevenueForInventoryDelta(-2, 1643, 3525, 9));
		assertEquals(141,
			shop.getRevenueDifferenceForStockChange(-2, 1643, 3525, 8, 1));
	}

	@Test
	public void detectsStockChangeForOneItemInMultiItemTrade()
	{
		Shop shop = new Shop();
		shop.buysAt = 70;
		shop.changePer = 2.0f;
		shop.defaultStocks = Map.of(1654, 3, 1692, 3);

		long expectedRevenue = shop.getRevenueForInventoryDelta(-1, 1654, 450, 24)
			+ shop.getRevenueForInventoryDelta(-1, 1692, 350, 18);
		long observedRevenue = shop.getRevenueForInventoryDelta(-1, 1654, 450, 23)
			+ shop.getRevenueForInventoryDelta(-1, 1692, 350, 18);

		assertEquals(266, expectedRevenue);
		assertEquals(275, observedRevenue);
		assertEquals(-9,
			shop.getRevenueDifferenceForStockChange(-1, 1654, 450, 24, -1));
	}

	@Test
	public void reconstructsTradeStockFromPostTransactionStock()
	{
		Shop shop = new Shop();
		shop.buysAt = 70;
		shop.changePer = 2.0f;
		shop.defaultStocks = Map.of(1654, 3);

		assertEquals(1_935, shop.getRevenueFromPostTransactionStock(-10, 1654, 450, 22));
	}

	@Test
	public void calculatesFractionalStockChangeWithoutFloatTruncation()
	{
		Shop shop = new Shop();
		shop.sellsAt = 100;
		shop.changePer = 0.1f;
		shop.defaultStocks = Map.of(1391, 5);

		assertEquals(7_014, shop.getRevenueBuyFrom(1, 1391, 7_000, 3));
	}

	@Test
	public void calculatesAstralRuneTradeAtAlternativeLiveStock()
	{
		Shop shop = new Shop();
		shop.sellsAt = 100;
		shop.changePer = 0.1f;
		shop.defaultStocks = Map.of(9075, 250);

		assertEquals(-183, shop.getRevenueForInventoryDelta(3, 9075, 50, 29));
		assertEquals(-182, shop.getRevenueForInventoryDelta(3, 9075, 50, 31));
	}

	@Test
	public void calculatesQueuedSaleFromPreTransactionStockSnapshot()
	{
		Shop shop = new Shop();
		shop.buysAt = 70;
		shop.changePer = 2.0f;
		shop.defaultStocks = Map.of(1641, 0);

		assertEquals(5_264, shop.getRevenueForInventoryDelta(-5, 1641, 2_025, 7));
	}

	@Test
	public void matchesTradeRevenueWhenQueuedStockChangesAcrossObservedRange()
	{
		Shop shop = new Shop();
		shop.buysAt = 70;
		shop.changePer = 2.0f;
		shop.defaultStocks = Map.of(1692, 3);

		assertEquals(980, shop.getRevenueForInventoryDelta(-5, 1692, 350, 8));
		assertEquals(1_155, shop.getRevenueForInventoryDelta(-5, 1692, 350, 3));
		assertEquals(-175,
			shop.getRevenueDifferenceForStockChange(-5, 1692, 350, 8, -5));
	}
}
