package com.hagglehelper;

import com.google.common.collect.ImmutableMap;
import com.hagglehelper.HaggleHelperConfig.InterfaceMode;
import java.awt.Color;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import javax.inject.Inject;

import lombok.ToString;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Item;
import net.runelite.api.gameval.ItemID;

@Slf4j
@ToString
public class Shop
{
	private static final int SELL_TO_FLOOR = 10;
	private static final Map<Integer, Long> FIXED_BUY_FROM_PRICE = ImmutableMap
		.<Integer, Long>builder()
		.put(981, 21000L)
		.put(21354, 1L)
		.put(11705, 75L)
		.put(11706, 75L)
		.build();

	@ToString.Exclude
	@Inject
	private transient HaggleHelperConfig config;

	@ToString.Exclude
	@Inject
	private transient TrackedItemsManager trackedItemsManager;

	@ToString.Exclude
	@Inject
	private transient Map<Integer, Integer> inventoryMap;

	@ToString.Exclude
	@Inject
	private transient boolean lumbridgeElite;

	String name;
	int containerId;
	int sellsAt;
	int buysAt;
	float changePer;
	Map<Integer, Integer> defaultStocks;
	Map<Integer, Integer> currentStocks;
	boolean isGeneral;
	final Map<Integer, Integer> queue = new HashMap<>();

	/*
	Have to apply Lumbridge Elite manually like this because Jagex messed up the implementation.
	
	Wiki data is incorrect because the rounding is reversed, eg. 145.6 rounds up to 146
	instead of down (or, more precisely, truncating towards zero) to 145 like it ought to 
	due to integer division. This is due to the way they are calculating the discounted price. 
	Rather than calculating 80% of the normal price (ie. setting the sellsAt to 104% from the 
	regular 130%), they first calculate 20% of the normal cost, which gets *rounded down* during 
	the integer division, then they *subtract* it from the cost; resulting in the final price 
	being effectively *rounded up*.
	
	For example, "Empty jug pack" has an item value of 140 gp. Hence, the usual 130% sellsAt 
	chest sells (full stock) for 140 * 1.3 = 182 gp. However, a 20% discount should result
	in a price of 182 * 0.8 = 145.6 or equivalently 140 * 1.04 = 145.6, which should get 
	rounded down during integer division to 145 gp. This is the price the wiki lists, but
	the price in game is actually 146 gp, because Jagex actually calculates it like this:
	182 * 0.2 = 36.4, which gets rounded down due to integer division to 36, then they 
	subtract it to give 182 - 36 = 146 gp, essentially resulting in the final price having
	been erroneously rounded up. 
	*/
	private long applyLumbridgeEliteDiscount(long price)
	{
		if (lumbridgeElite && name.contains("Culinaromancer"))
		{
			price -= price / 5;
		}
		return price;
	}

	public int getStock(int itemId)
	{
		return currentStocks != null
			? currentStocks.getOrDefault(itemId, 0) + queue.getOrDefault(itemId, 0)
			: 0;
	}

	public int getStock(HighlightedItem item)
	{
		return getStock(item.id);
	}

	@SuppressWarnings("null")
	public boolean updateStock(Item[] items, int containerId)
	{
		this.containerId = containerId;
		log.debug("Updating items={} on shop={}", items, this);
		Map<Integer, Integer> newStocks = Arrays.stream(items)
			.filter(item -> item.getId() > 0)
			.collect(Collectors.toMap(Item::getId, Item::getQuantity));

		if (newStocks.equals(currentStocks))
		{
			log.debug("Stock unchanged");
			return false;
		}

		if (currentStocks != null && !queue.isEmpty())
		{
			for (Item item : items)
			{
				int itemId = item.getId();
				int queued = queue.getOrDefault(itemId, 0);
				if (queued != 0)
				{
					int previousStock = currentStocks.getOrDefault(itemId, 0);
					int newStock = newStocks.get(itemId);
					log.debug("queued item, queued={} previousStock={} currentStock={}", queued,
						previousStock, newStock);

					int newQueued = queued - newStock + previousStock;
					if (newQueued != 0)
					{
						queue.put(itemId, newQueued);
						log.debug("newQueued={}", newQueued);
					}
					else
					{
						queue.remove(itemId);
						log.debug("removed queued");
					}
				}
			}
		}

		currentStocks = newStocks;
		return true;
	}

	public int getStockDelta(int itemId, int currentStock)
	{
		int defaultStock = defaultStocks.getOrDefault(itemId, 0);
		return defaultStock - currentStock;
	}

	public int getStockDelta(int itemId)
	{
		return getStockDelta(itemId, getStock(itemId));
	}

	public int getStockDelta(HighlightedItem item)
	{
		return getStockDelta(item.id);
	}

	private long getItemPrice(int itemId, long itemValue, int multiplier)
	{
		int delta = getStockDelta(itemId);
		return (long) Math.floor(itemValue * (multiplier + delta * (double) changePer) / 100.0);
	}

	public long getItemPrice(HighlightedItem item)
	{
		return item.mode == InterfaceMode.INVENTORY
			? getItemPriceSellTo(item.id, item.value)
			: getItemPriceBuyFrom(item.id, item.value);
	}

	public long getItemPriceSellTo(HighlightedItem item)
	{
		return getItemPriceSellTo(item.id, item.value);
	}

	public long getItemPriceSellTo(int itemId, long itemValue)
	{
		return Math.max(getItemPrice(itemId, itemValue, buysAt),
			(long) SELL_TO_FLOOR * itemValue / 100);
	}

	public long getItemPriceBuyFrom(HighlightedItem item)
	{
		return getItemPriceBuyFrom(item.id, item.value);
	}

	public long getItemPriceBuyFrom(int itemId, long itemValue)
	{
		if (FIXED_BUY_FROM_PRICE.containsKey(itemId))
		{
			return FIXED_BUY_FROM_PRICE.get(itemId);
		}
		return Math.max(1, applyLumbridgeEliteDiscount(
			Math.max(getItemPrice(itemId, itemValue, sellsAt),
				(long) Math.floor((sellsAt - 100) * itemValue / 100.0))
		));
	}

	public int getNumProfitableSellTo(int itemId, long cost, long itemValue)
	{
		if (changePer == 0)
		{
			return getItemPriceSellTo(itemId, itemValue) > cost + config.profitThreshold()
				? inventoryMap.getOrDefault(itemId, 0)
				: 0;
		}

		double percent = 100.0 * (cost + config.profitThreshold()) / itemValue;
		double num = (buysAt - percent) / changePer;
		return Math.max(0, (int) Math.ceil(num) + getStockDelta(itemId));
	}

	public int getNumProfitableSellTo(HighlightedItem item)
	{
		return getNumProfitableSellTo(item.id, item.cost, item.value);
	}

	public int getNumProfitableBuyFrom(int itemId, long cost, long itemValue)
	{
		if (FIXED_BUY_FROM_PRICE.containsKey(itemId))
		{
			return 0;
		}

		if (changePer == 0)
		{
			return getItemPriceBuyFrom(itemId, itemValue) + config.profitThreshold() < cost
				? getStock(itemId)
				: 0;
		}

		int lumbModifier = lumbridgeElite && name.contains("Culinaromancer")
			? 20
			: 0;

		double percent = 100.0 * (cost - config.profitThreshold()) / itemValue;
		double num = (percent - sellsAt + lumbModifier) / changePer;
		int adjustedNum = Math.max(0, (int) Math.ceil(num) - getStockDelta(itemId));
		return Math.min(getStock(itemId), adjustedNum);
	}

	public int getNumProfitableBuyFrom(HighlightedItem item)
	{
		return getNumProfitableBuyFrom(item.id, item.cost, item.value);
	}

	public long getTotalProfitSellTo(int itemId, long cost, long itemValue)
	{
		int num = getNumProfitableSellTo(itemId, cost, itemValue);
		return getProfitSellTo(num, itemId, cost, itemValue);
	}

	public long getTotalProfitSellTo(HighlightedItem item)
	{
		return getTotalProfitSellTo(item.id, item.cost, item.value);
	}

	public long getTotalProfitBuyFrom(int itemId, long cost, long itemValue)
	{
		int num = getNumProfitableBuyFrom(itemId, cost, itemValue);
		return getProfitBuyFrom(num, itemId, cost, itemValue);
	}

	public long getTotalProfitBuyFrom(HighlightedItem item)
	{
		return getTotalProfitBuyFrom(item.id, item.cost, item.value);
	}

	public long getRevenueBuyFrom(int quantity, HighlightedItem item)
	{
		return getRevenueBuyFrom(quantity, item.id, item.value);
	}

	public long getRevenueBuyFrom(int quantity, int itemId, long itemValue)
	{
		return getRevenueBuyFrom(quantity, itemId, itemValue, getStock(itemId));
	}

	public long getRevenueBuyFrom(int quantity, int itemId, long itemValue, int currentStock)
	{
		if (quantity <= 0)
		{
			return 0;
		}

		double pricePercent = sellsAt + (double) changePer * getStockDelta(itemId, currentStock);
		long revenue = 0;
		for (int i = 0; i < quantity; i++, pricePercent += changePer)
		{
			revenue += FIXED_BUY_FROM_PRICE.containsKey(itemId)
				? FIXED_BUY_FROM_PRICE.get(itemId)
				: Math.max(1, applyLumbridgeEliteDiscount(
					(long) Math.floor(Math.max(pricePercent, sellsAt - 100) * itemValue / 100.0)
				));
		}

		return revenue;
	}

	public long getRevenueSellTo(int quantity, HighlightedItem item)
	{
		return getRevenueSellTo(quantity, item.id, item.value);
	}

	public long getRevenueSellTo(int quantity, int itemId, long itemValue)
	{
		return getRevenueSellTo(quantity, itemId, itemValue, getStock(itemId));
	}

	public long getRevenueSellTo(int quantity, int itemId, long itemValue, int currentStock)
	{
		if (quantity <= 0)
		{
			return 0;
		}

		double pricePercent = buysAt + (double) changePer * getStockDelta(itemId, currentStock);
		long revenue = 0;
		for (int i = 0; i < quantity; i++, pricePercent -= changePer)
		{
			revenue += (long) Math.floor(Math.max(pricePercent, SELL_TO_FLOOR) * itemValue / 100.0);
		}

		return revenue;
	}

	public long getRevenueForInventoryDelta(int inventoryDelta, int itemId, long itemValue,
		int currentStock)
	{
		return inventoryDelta < 0
			? getRevenueSellTo(-inventoryDelta, itemId, itemValue, currentStock)
			: -getRevenueBuyFrom(inventoryDelta, itemId, itemValue, currentStock);
	}

	public long getRevenueFromPostTransactionStock(int inventoryDelta, int itemId, long itemValue,
		int postTransactionStock)
	{
		return getRevenueForInventoryDelta(
			inventoryDelta, itemId, itemValue, postTransactionStock + inventoryDelta);
	}

	public long getRevenueDifferenceForStockChange(int inventoryDelta, int itemId,
		long itemValue, int currentStock, int stockChange)
	{
		return getRevenueForInventoryDelta(inventoryDelta, itemId, itemValue, currentStock)
			- getRevenueForInventoryDelta(inventoryDelta, itemId, itemValue,
				currentStock + stockChange);
	}

	public long getProfitSellTo(int quantity, HighlightedItem item)
	{
		return getProfitSellTo(quantity, item.id, item.cost, item.value);
	}

	public long getProfitSellTo(int quantity, int itemId, long cost, long itemValue)
	{
		return quantity > 0 ? getRevenueSellTo(quantity, itemId, itemValue) - cost * quantity : 0;
	}

	public long getProfitBuyFrom(int quantity, HighlightedItem item)
	{
		return getProfitBuyFrom(quantity, item.id, item.cost, item.value);
	}

	public long getProfitBuyFrom(int quantity, int itemId, long cost, long itemValue)
	{
		return quantity > 0 ? cost * quantity - getRevenueBuyFrom(quantity, itemId, itemValue) : 0;
	}

	public Color getColorSellTo(HighlightedItem item)
	{
		return getColor(
			getProfitSellTo(1, item),
			getProfitSellTo(5, item),
			getProfitSellTo(10, item),
			getNumProfitableSellTo(item),
			getTotalProfitSellTo(item)
		);
	}

	public Color getColorBuyFrom(HighlightedItem item)
	{
		return getColor(
			getProfitBuyFrom(1, item),
			getProfitBuyFrom(5, item),
			getProfitBuyFrom(10, item),
			getNumProfitableBuyFrom(item),
			getTotalProfitBuyFrom(item)
		);
	}

	private Color getColor(long profit1, long profit5, long profit10, int numProfitable, long maxProfit)
	{
		int profitThreshold = config.profitThreshold();
		int bulkLossAllowance = config.bulkLossAllowance();

		if (maxProfit <= profitThreshold)
		{
			return config.unprofitableColor();
		}
		else if (profit10 > 10L * profitThreshold && profit10 > Math.max(profit5, profit1) &&
			(numProfitable >= 10 || maxProfit - profit10 < bulkLossAllowance))
		{
			return config.tenProfitableColor();
		}
		else if (profit5 > 5L * profitThreshold && profit5 > profit1 && (numProfitable >= 5 ||
			maxProfit - profit5 < bulkLossAllowance))
		{
			return config.fiveProfitableColor();
		}
		else
		{
			return config.oneProfitableColor();
		}
	}

	public boolean isTradableWith(int itemId)
	{
		int unnotedId = trackedItemsManager.getUnnotedId(itemId);
		return isGeneral || defaultStocks.containsKey(itemId) || currentStocks.containsKey(
			itemId) || defaultStocks.containsKey(unnotedId) || currentStocks.containsKey(unnotedId);
	}

	public boolean isTradableWith(HighlightedItem item)
	{
		return isTradableWith(item.id);
	}

	public Long processTransaction(String menuOption, HighlightedItem item)
		throws UnprofitableTransactionException
	{
		if (!isTradableWith(item))
		{
			return null;
		}

		int amount = Integer.parseInt(menuOption.replaceAll("\\D", ""));
		if (item.mode == InterfaceMode.SHOP)
		{
			amount = Math.min(amount, getStock(item.id));
			int playerCoins = inventoryMap.getOrDefault(ItemID.COINS, 0);
			long cost = getRevenueBuyFrom(amount, item.id, item.value);
			if (cost > playerCoins)
			{

				for (int i = 0; i < amount; i++)
				{
					cost = getRevenueBuyFrom(i + 1, item.id, item.value);
					if (cost > playerCoins)
					{
						log.debug(
							"Not enough coins to buy, limiting purchase to: i={} amount={} cost={} playerCoins={} item={}",
							i, amount, cost, playerCoins, item);
						amount = i;
						break;
					}
				}
			}
		}
		else
		{
			amount = Math.min(amount, inventoryMap.getOrDefault(item.id, 0));
		}

		long profit = item.mode == InterfaceMode.INVENTORY
			? getProfitSellTo(amount, item)
			: getProfitBuyFrom(amount, item);
		long profitDelta = item.maxProfit - profit;

		int queued = queue.getOrDefault(item.id, 0);
		if (queued != 0)
		{
			log.debug("Transaction while queued, queued={} amount={} item={}", queued, amount,
				item);
		}

		if (profit > amount * (long) config.profitThreshold() && (amount <= item.numProfitable ||
			profitDelta <= config.bulkLossAllowance()))
		{
			log.debug(
				"Allowing profitable transaction: amount={} queued={} profit={} profitDelta={} item={}",
				amount, queued, profit, profitDelta, item);

			queue.put(item.id, queued + (item.mode == InterfaceMode.INVENTORY
				? Math.min(amount, inventoryMap.get(item.id))
				: -Math.min(amount, getStock(item.id)))
			);

			item.numProfitable -= amount;
			item.maxProfit -= profit;
			item.currentPrice = getItemPrice(item);
			return profit;
		}

		log.debug("Blocked transaction: amount={} queued={} profit={} profitDelta={} item={}",
			amount, queued, profit, profitDelta, item);
		throw new UnprofitableTransactionException();
	}

	public static class UnprofitableTransactionException extends Exception
	{
	}
}
