package com.hagglehelper;

import lombok.Getter;

@Getter
public class TrackedItem
{
	private final int itemId;
	private final String name;
	private final long cost;
	private final long value;

	public TrackedItem(int itemId, String name, long cost, long value)
	{
		this.itemId = itemId;
		this.name = name;
		this.cost = cost;
		this.value = value;
	}

}