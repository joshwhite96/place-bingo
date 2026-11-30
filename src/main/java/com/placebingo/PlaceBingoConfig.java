package com.placebingo;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(PlaceBingoConfig.GROUP)
public interface PlaceBingoConfig extends Config
{
	String GROUP = "placebingo";

	@ConfigItem(
		keyName = "scriptUrl",
		name = "Bingo sheet URL",
		description = "The web app URL from the bingo Google Sheet (ask an admin)",
		position = 1
	)
	default String scriptUrl()
	{
		return "";
	}

	@ConfigItem(
		keyName = "eventKey",
		name = "Event key",
		description = "The event key from the bingo Google Sheet (ask an admin)",
		secret = true,
		position = 2
	)
	default String eventKey()
	{
		return "";
	}

	@ConfigItem(
		keyName = "screenshots",
		name = "Post screenshots to Discord",
		description = "Take a screenshot of bingo drops and post it to your team's proof channel",
		position = 3
	)
	default boolean screenshots()
	{
		return true;
	}

	@ConfigItem(
		keyName = "chatMessages",
		name = "Chat messages",
		description = "Show a chat message when a drop counts for the bingo",
		position = 4
	)
	default boolean chatMessages()
	{
		return true;
	}
}
