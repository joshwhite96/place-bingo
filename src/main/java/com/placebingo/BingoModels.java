package com.placebingo;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** JSON shapes exchanged with the bingo Google Sheet's Apps Script. */
final class BingoModels
{
	private BingoModels()
	{
	}

	/** Lower-cases and trims an item or player name for matching. */
	static String normalize(String s)
	{
		return s == null ? "" : s.replace('\u00A0', ' ').trim().toLowerCase();
	}

	/** Response from the sheet's doGet. */
	static class BingoState
	{
		boolean ok;
		String error;
		String eventName;
		String status;
		String team;
		String webhook;
		String bountyWebhook;
		int myPoints;
		int myDrops;
		List<BingoItem> items;
		List<TileState> board;
		List<Standing> standings;
		List<Bounty> bounties;

		private transient Map<String, BingoItem> lookup;

		boolean isLive()
		{
			return "Live".equalsIgnoreCase(status);
		}

		/** Lower-cased item name → item, for matching drops. */
		Map<String, BingoItem> itemLookup()
		{
			if (lookup == null)
			{
				Map<String, BingoItem> m = new HashMap<>();
				if (items != null)
				{
					for (BingoItem i : items)
					{
						if (i.item != null)
						{
							m.putIfAbsent(normalize(i.item), i);
						}
					}
				}
				lookup = m;
			}
			return lookup;
		}

		/** Lower-cased item names of bounties that are live right now. */
		Set<String> liveBountyItems()
		{
			Set<String> set = new HashSet<>();
			for (Bounty b : bountiesOrEmpty())
			{
				if (b.isLive() && b.item != null && !b.item.isEmpty())
				{
					set.add(normalize(b.item));
				}
			}
			return set;
		}

		List<Bounty> bountiesOrEmpty()
		{
			return bounties == null ? Collections.emptyList() : bounties;
		}

		List<TileState> boardOrEmpty()
		{
			return board == null ? Collections.emptyList() : board;
		}

		List<Standing> standingsOrEmpty()
		{
			return standings == null ? Collections.emptyList() : standings;
		}
	}

	static class BingoItem
	{
		String item;
		int points;
		int tile;
	}

	static class TileState
	{
		int tile;
		String name;
		String description;
		String bestItem;
		int points;
		String by;
		String dropId;
		int maxPoints;
	}

	static class Bounty
	{
		String id;
		String title;
		String item;
		int bonus;
		String status;
		long startMs;
		long endMs;
		String claimedBy;
		String claimedPlayer;

		boolean isLive()
		{
			return "Live".equalsIgnoreCase(status) && (endMs == 0 || System.currentTimeMillis() < endMs);
		}
	}

	static class Standing
	{
		String team;
		int tiles;
		int points;
		int rank;
	}

	/** Body sent to the sheet's doPost. */
	static class DropSubmission
	{
		final String key;
		final String player;
		final String item;
		final String source;
		final String clientId;

		DropSubmission(String key, String player, String item, String source, String clientId)
		{
			this.key = key;
			this.player = player;
			this.item = item;
			this.source = source;
			this.clientId = clientId;
		}
	}

	/** Response from the sheet's doPost. */
	static class DropResult
	{
		boolean ok;
		String error;
		String status;
		String team;
		int tile;
		String tileName;
		String item;
		int points;
		int previousBest;
		boolean upgrade;
		String dropId;
		boolean bounty;
		String bountyTitle;
	}
}
