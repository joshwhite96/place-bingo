package com.placebingo;

import com.google.inject.Provides;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.task.Schedule;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

@Slf4j
@PluginDescriptor(
	name = "pLace Bingo",
	description = "Tracks pLace clan bingo drops, shows your team's board, and posts proof to Discord",
	tags = {"bingo", "clan", "drops", "event", "discord"}
)
public class PlaceBingoPlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private PlaceBingoConfig config;

	@Inject
	private ItemManager itemManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private DrawManager drawManager;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private ScheduledExecutorService executor;

	@Inject
	private BingoApiClient api;

	private BingoPanel panel;
	private NavigationButton navButton;

	private volatile BingoModels.BingoState state;
	private volatile String playerName;
	private boolean refreshOnNextTick;

	@Provides
	PlaceBingoConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PlaceBingoConfig.class);
	}

	@Override
	protected void startUp()
	{
		panel = new BingoPanel(this::refresh);
		navButton = NavigationButton.builder()
			.tooltip("pLace Bingo")
			.icon(createIcon())
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		refreshOnNextTick = true;
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		navButton = null;
		panel = null;
		state = null;
		playerName = null;
	}

	/* ───────────── Keeping the board up to date ───────────── */

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			playerName = null;
			state = null;
			if (panel != null)
			{
				panel.showMessage("Log in to see your team's board.");
			}
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (playerName == null)
		{
			Player local = client.getLocalPlayer();
			if (local != null && local.getName() != null)
			{
				playerName = Text.sanitize(local.getName());
				refreshOnNextTick = true;
			}
		}
		if (refreshOnNextTick)
		{
			refreshOnNextTick = false;
			refresh();
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (PlaceBingoConfig.GROUP.equals(event.getGroup()))
		{
			refresh();
		}
	}

	@Schedule(period = 60, unit = ChronoUnit.SECONDS, asynchronous = true)
	public void scheduledRefresh()
	{
		refresh();
	}

	private void refresh()
	{
		BingoPanel p = panel;
		if (p == null)
		{
			return;
		}
		if (config.scriptUrl().trim().isEmpty() || config.eventKey().trim().isEmpty())
		{
			p.showMessage("Enter the bingo sheet URL and event key in this plugin's settings (ask an admin).");
			return;
		}
		String name = playerName;
		if (name == null)
		{
			p.showMessage("Log in to see your team's board.");
			return;
		}

		api.fetchState(config.scriptUrl(), config.eventKey(), name, s ->
		{
			if (!s.ok)
			{
				p.showMessage("bad_key".equals(s.error)
					? "The event key is wrong. Check it with an admin."
					: "Bingo sheet error: " + s.error);
				return;
			}
			state = s;
			p.update(s);
		}, p::showMessage);
	}

	/* ───────────── Drop detection ───────────── */

	@Subscribe
	public void onLootReceived(LootReceived event)
	{
		BingoModels.BingoState s = state;
		String name = playerName;
		if (s == null || name == null || s.team == null || !s.isLive())
		{
			return;
		}

		Map<String, BingoModels.BingoItem> lookup = s.itemLookup();
		Set<String> bountyItems = s.liveBountyItems();
		Set<String> seen = new HashSet<>();
		for (ItemStack stack : event.getItems())
		{
			String itemName = itemManager.getItemComposition(stack.getId()).getName();
			String key = normalize(itemName);
			if ((lookup.containsKey(key) || bountyItems.contains(key)) && seen.add(key))
			{
				submitDrop(name, itemName, event.getName());
			}
		}
	}

	private void submitDrop(String player, String itemName, String source)
	{
		CompletableFuture<byte[]> screenshot = config.screenshots()
			? captureScreenshot()
			: CompletableFuture.completedFuture(null);

		BingoModels.DropSubmission drop = new BingoModels.DropSubmission(
			config.eventKey().trim(), player, itemName, source, UUID.randomUUID().toString());

		api.submitDrop(config.scriptUrl(), drop, result ->
		{
			if (!result.ok)
			{
				if (!"not_on_board".equals(result.error))
				{
					chat("Drop not counted: " + explain(result.error));
				}
				return;
			}

			chat(result.bounty
				? "Bounty claimed! " + result.bountyTitle + ": +" + result.points + " pts for " + result.team + "!"
				: result.upgrade
				? result.item + " counted! Tile " + result.tile + " (" + result.tileName + "): "
					+ result.previousBest + " → " + result.points + " pts."
				: result.item + " logged. Tile " + result.tile + " is already at "
					+ result.previousBest + " pts.");

			BingoModels.BingoState s = state;
			String webhook = s == null ? null
				: (result.bounty && s.bountyWebhook != null && !s.bountyWebhook.trim().isEmpty() ? s.bountyWebhook : s.webhook);
			if (webhook != null && !webhook.trim().isEmpty())
			{
				screenshot.thenAccept(png -> api.postToDiscord(webhook, discordText(player, source, result), png));
			}
			refresh();
		}, error -> chat(error + " Take a screenshot of your drop and tell an admin."));
	}

	private CompletableFuture<byte[]> captureScreenshot()
	{
		CompletableFuture<byte[]> result = new CompletableFuture<>();
		drawManager.requestNextFrameListener(image ->
			executor.execute(() ->
			{
				try (ByteArrayOutputStream out = new ByteArrayOutputStream())
				{
					BufferedImage img = ImageUtil.bufferedImageFromImage(image);
					ImageIO.write(img, "png", out);
					result.complete(out.toByteArray());
				}
				catch (IOException e)
				{
					log.warn("Screenshot failed", e);
					result.complete(null);
				}
			}));
		// If the client isn't drawing (e.g. minimized), post without a screenshot
		return result.completeOnTimeout(null, 5, TimeUnit.SECONDS);
	}

	/* ───────────── Messages ───────────── */

	private void chat(String text)
	{
		if (!config.chatMessages())
		{
			return;
		}
		String msg = new ChatMessageBuilder()
			.append(ChatColorType.HIGHLIGHT)
			.append("[pLace Bingo] ")
			.append(ChatColorType.NORMAL)
			.append(text)
			.build();
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.GAMEMESSAGE)
			.runeLiteFormattedMessage(msg)
			.build());
	}

	private static String discordText(String player, String source, BingoModels.DropResult r)
	{
		if (r.bounty)
		{
			return "**" + player + "** (" + r.team + ") claimed the bounty **" + r.bountyTitle + "** with **" + r.item + "**"
				+ (source == null || source.isEmpty() ? "" : " from " + source)
				+ "\n+" + r.points + " pts" + "\nDrop ID: " + r.dropId;
		}
		String change = r.upgrade
			? "upgrade from " + r.previousBest + " pts"
			: "team already has " + r.previousBest + " pts";
		return "**" + player + "** (" + r.team + ") got **" + r.item + "**"
			+ (source == null || source.isEmpty() ? "" : " from " + source)
			+ "\nTile " + r.tile + " — " + r.tileName + ": " + r.points + " pts (" + change + ")"
			+ "\nDrop ID: " + r.dropId;
	}

	private static String explain(String error)
	{
		if (error == null)
		{
			return "unknown error.";
		}
		switch (error)
		{
			case "unknown_player":
				return "your RSN isn't on the Team Roster. Ask an admin to add you.";
			case "bad_key":
				return "the event key in the plugin settings is wrong.";
			case "event_not_live":
			case "event_not_started":
				return "the event isn't live right now.";
			case "event_ended":
				return "the event has ended.";
			default:
				return error + ".";
		}
	}

	static String normalize(String s)
	{
		return BingoModels.normalize(s);
	}

	private static BufferedImage createIcon()
	{
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(new Color(0xDC8A00));
		g.fillRoundRect(0, 0, 16, 16, 4, 4);
		g.setColor(new Color(0x1E1E1E));
		g.setStroke(new BasicStroke(1f));
		for (int i = 1; i < 3; i++)
		{
			int p = 1 + i * 14 / 3;
			g.drawLine(p, 2, p, 13);
			g.drawLine(2, p, 13, p);
		}
		g.dispose();
		return img;
	}
}
