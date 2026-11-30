package com.placebingo;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/** Side panel: team board, selected tile details, and standings. */
class BingoPanel extends PluginPanel
{
	private static final Color TILE_EMPTY = ColorScheme.DARKER_GRAY_COLOR;
	private static final Color TILE_PARTIAL = new Color(0x8A6D1E);
	private static final Color TILE_MAXED = new Color(0x2E7D32);

	private final JLabel title = new JLabel("pLace Bingo");
	private final JLabel status = new JLabel(" ");
	private final JLabel team = new JLabel(" ");
	private final JLabel me = new JLabel(" ");
	private final JLabel message = new JLabel();
	private final JLabel bountyTitle = new JLabel("Current bounty");
	private final JLabel bountyBody = new JLabel();
	private final JPanel grid = new JPanel();
	private final JLabel details = new JLabel();
	private final JPanel standings = new JPanel(new GridLayout(0, 1, 0, 2));
	private final JLabel standingsTitle = new JLabel();
	private boolean standingsOpen = false;
	private String standingsSummary = "";

	/** Tile the player last clicked, kept across refreshes (0 = none). */
	private int selectedTile;

	BingoPanel(Runnable onRefresh)
	{
		super();
		setBorder(new EmptyBorder(10, 10, 10, 10));
		setLayout(new BorderLayout());

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(ColorScheme.BRAND_ORANGE);
		status.setFont(FontManager.getRunescapeSmallFont());
		team.setFont(FontManager.getRunescapeFont());
		me.setFont(FontManager.getRunescapeSmallFont());
		me.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		me.setToolTipText("Points your drops added to the team, plus bounties you claimed");
		message.setFont(FontManager.getRunescapeSmallFont());
		message.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

		bountyTitle.setFont(FontManager.getRunescapeBoldFont());
		bountyTitle.setForeground(ColorScheme.BRAND_ORANGE);
		bountyTitle.setBorder(new EmptyBorder(10, 0, 4, 0));
		bountyBody.setFont(FontManager.getRunescapeSmallFont());
		bountyBody.setForeground(Color.WHITE);
		bountyBody.setOpaque(true);
		bountyBody.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		bountyBody.setBorder(new EmptyBorder(6, 6, 6, 6));

		grid.setBorder(new EmptyBorder(8, 0, 8, 0));
		details.setFont(FontManager.getRunescapeSmallFont());
		details.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		details.setText(html("Click a tile for details."));

		standingsTitle.setFont(FontManager.getRunescapeBoldFont());
		standingsTitle.setBorder(new EmptyBorder(10, 0, 4, 0));
		standingsTitle.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
		standingsTitle.setToolTipText("Click to show or hide the standings");
		standingsTitle.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				standingsOpen = !standingsOpen;
				applyStandingsToggle();
			}
		});
		applyStandingsToggle();

		JButton refresh = new JButton("Refresh");
		refresh.addActionListener(e -> onRefresh.run());

		for (JLabel l : new JLabel[]{title, status, team, me, message, bountyTitle, bountyBody, details, standingsTitle})
		{
			l.setAlignmentX(LEFT_ALIGNMENT);
		}
		grid.setAlignmentX(LEFT_ALIGNMENT);
		standings.setAlignmentX(LEFT_ALIGNMENT);
		refresh.setAlignmentX(LEFT_ALIGNMENT);

		content.add(title);
		content.add(status);
		content.add(team);
		content.add(me);
		content.add(message);
		content.add(bountyTitle);
		content.add(bountyBody);
		content.add(grid);
		content.add(details);
		content.add(standingsTitle);
		content.add(standings);
		content.add(javax.swing.Box.createVerticalStrut(10));
		content.add(refresh);

		add(content, BorderLayout.NORTH);
		showMessage("Loading…");
	}

	/** Show a notice instead of the board (not configured, logged out, errors). */
	void showMessage(String text)
	{
		SwingUtilities.invokeLater(() ->
		{
			message.setText(html(text));
			message.setVisible(true);
			revalidate();
			repaint();
		});
	}

	void update(BingoModels.BingoState state)
	{
		SwingUtilities.invokeLater(() ->
		{
			title.setText(state.eventName == null || state.eventName.isEmpty() ? "pLace Bingo" : state.eventName);
			status.setText("Event: " + (state.status == null ? "?" : state.status));
			status.setForeground(state.isLive() ? TILE_MAXED.brighter() : ColorScheme.LIGHT_GRAY_COLOR);

			if (state.team == null)
			{
				team.setText(" ");
				me.setVisible(false);
				showMessage("Your RSN isn't on the Team Roster. Ask an admin to add you.");
			}
			else
			{
				int pts = 0;
				for (BingoModels.TileState t : state.boardOrEmpty())
				{
					pts += t.points;
				}
				for (BingoModels.Standing st : state.standingsOrEmpty())
				{
					if (state.team.equals(st.team))
					{
						pts = st.points; // includes bounty points
					}
				}
				team.setText(state.team + " — " + pts + " pts");
				me.setText("You: " + state.myPoints + " pts contributed"
					+ (state.myDrops > 0 ? " (" + state.myDrops + (state.myDrops == 1 ? " drop)" : " drops)") : ""));
				me.setVisible(true);
				message.setVisible(false);
			}

			buildBounties(state.bountiesOrEmpty());
			Map<Integer, List<BingoModels.BingoItem>> items = itemsByTile(state);
			buildGrid(state.boardOrEmpty(), items);
			buildStandings(state.standingsOrEmpty(), state.team);
			revalidate();
			repaint();
		});
	}

	private void buildGrid(List<BingoModels.TileState> allTiles, Map<Integer, List<BingoModels.BingoItem>> items)
	{
		grid.removeAll();
		// Tiles with no name and no drops aren't in play, so leave them off the board
		List<BingoModels.TileState> board = new ArrayList<>();
		for (BingoModels.TileState t : allTiles)
		{
			boolean named = t.name != null && !t.name.trim().isEmpty();
			if (named || items.containsKey(t.tile))
			{
				board.add(t);
			}
		}
		if (board.isEmpty())
		{
			grid.setVisible(false);
			details.setVisible(false);
			return;
		}
		int cols = (int) Math.ceil(Math.sqrt(board.size()));
		grid.setLayout(new GridLayout(0, cols, 3, 3));

		for (BingoModels.TileState t : board)
		{
			JLabel cell = new JLabel(String.valueOf(t.tile), SwingConstants.CENTER);
			cell.setOpaque(true);
			cell.setFont(FontManager.getRunescapeSmallFont());
			cell.setPreferredSize(new Dimension(36, 36));
			cell.setBorder(BorderFactory.createLineBorder(ColorScheme.DARK_GRAY_COLOR));
			cell.setBackground(t.points <= 0 ? TILE_EMPTY : (t.maxPoints > 0 && t.points >= t.maxPoints ? TILE_MAXED : TILE_PARTIAL));
			cell.setForeground(Color.WHITE);
			List<BingoModels.BingoItem> drops = items.getOrDefault(t.tile, Collections.emptyList());
			cell.setToolTipText(tileSummary(t));
			cell.addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseClicked(MouseEvent e)
				{
					selectedTile = t.tile;
					details.setText(tileDetails(t, drops));
				}
			});
			grid.add(cell);

			if (t.tile == selectedTile)
			{
				details.setText(tileDetails(t, drops));
			}
		}
		grid.setVisible(true);
		details.setVisible(true);
	}

	/** Only bounties that are live right now; the box hides when there are none. */
	private void buildBounties(List<BingoModels.Bounty> bounties)
	{
		StringBuilder sb = new StringBuilder();
		int live = 0;
		for (BingoModels.Bounty b : bounties)
		{
			if (!b.isLive())
			{
				continue;
			}
			if (live++ > 0)
			{
				sb.append("<br><br>");
			}
			sb.append("<b>").append(esc(b.title)).append("</b>")
				.append("<br>Get: <font color='#ffb400'>").append(esc(b.item)).append("</font>")
				.append("<br>Bonus: <font color='#6fd36f'>+").append(b.bonus).append(" pts</font> (first team only)");
			if (b.endMs > 0)
			{
				sb.append("<br><font color='#a5a5a5'>Ends in ").append(timeLeft(b.endMs)).append("</font>");
			}
		}

		if (live == 0)
		{
			bountyTitle.setVisible(false);
			bountyBody.setVisible(false);
			return;
		}
		bountyTitle.setText(live > 1 ? "Current bounties (" + live + ")" : "Current bounty");
		bountyBody.setText(html(sb.toString()));
		bountyTitle.setVisible(true);
		bountyBody.setVisible(true);
	}

	private static String timeLeft(long targetMs)
	{
		long mins = Math.max(0, (targetMs - System.currentTimeMillis()) / 60000);
		if (mins < 1)
		{
			return "under a minute";
		}
		long h = mins / 60;
		long m = mins % 60;
		return h > 0 ? h + "h " + m + "m" : m + "m";
	}

	private void buildStandings(List<BingoModels.Standing> rows, String myTeam)
	{
		standings.removeAll();
		List<BingoModels.Standing> sorted = new ArrayList<>(rows);
		sorted.sort((a, b) -> Integer.compare(b.points, a.points));
		standingsSummary = "";
		for (int i = 0; i < sorted.size(); i++)
		{
			BingoModels.Standing s = sorted.get(i);
			boolean mine = s.team != null && s.team.equals(myTeam);
			if (mine)
			{
				standingsSummary = " (you're #" + (i + 1) + " of " + sorted.size() + ")";
			}
			JLabel row = new JLabel(s.team + "   " + s.points + " pts · " + s.tiles + " tiles");
			row.setFont(FontManager.getRunescapeSmallFont());
			row.setForeground(mine ? ColorScheme.BRAND_ORANGE : Color.WHITE);
			standings.add(row);
		}
		applyStandingsToggle();
	}

	/** Collapsed by default; the header shows your rank so it's useful even when closed. */
	private void applyStandingsToggle()
	{
		standingsTitle.setText((standingsOpen ? "[-] " : "[+] ") + "Standings" + standingsSummary);
		standings.setVisible(standingsOpen);
		revalidate();
		repaint();
	}

	/** Short hover text. */
	private static String tileSummary(BingoModels.TileState t)
	{
		String status = t.points > 0
			? t.points + (t.maxPoints > 0 ? "/" + t.maxPoints : "") + " pts"
			: "not completed";
		return html("<b>#" + t.tile + " " + esc(t.name) + "</b><br>" + status + "<br><i>Click for drop list</i>");
	}

	/** Full detail shown under the board: current best plus every qualifying drop. */
	private static String tileDetails(BingoModels.TileState t, List<BingoModels.BingoItem> drops)
	{
		StringBuilder sb = new StringBuilder("<b>#").append(t.tile).append(' ').append(esc(t.name)).append("</b>");
		if (t.description != null && !t.description.trim().isEmpty())
		{
			sb.append("<br><font color='#a5a5a5'>").append(esc(t.description)).append("</font>");
		}

		if (t.points > 0)
		{
			sb.append("<br>Your team: <font color='#6fd36f'>").append(esc(t.bestItem))
				.append(" (").append(t.points).append(" pts)</font> by ").append(esc(t.by));
		}
		else
		{
			sb.append("<br>Your team: <font color='#a5a5a5'>nothing yet</font>");
		}

		int bestGain = 0;
		int openDrops = 0;
		for (BingoModels.BingoItem d : drops)
		{
			if (d.points > t.points)
			{
				openDrops++;
				bestGain = Math.max(bestGain, d.points - t.points);
			}
		}
		if (!drops.isEmpty())
		{
			sb.append(openDrops == 0
				? "<br><font color='#6fd36f'><b>Maxed out</b></font>"
				: "<br><font color='#ffb400'><b>Still open:</b> up to +" + bestGain + " pts</font>");
		}

		sb.append("<br><br><b>Qualifying drops</b>");
		if (drops.isEmpty())
		{
			sb.append("<br><font color='#a5a5a5'>None set up yet. Ask an admin.</font>");
		}
		for (BingoModels.BingoItem d : drops)
		{
			boolean held = t.points > 0 && d.item.equalsIgnoreCase(t.bestItem);
			boolean upgrade = d.points > t.points;
			String color = held ? "#6fd36f" : (upgrade ? "#ffffff" : "#777777");
			sb.append("<br><font color='").append(color).append("'>")
				.append(held ? "> " : "- ")
				.append(esc(d.item)).append(" : ").append(d.points).append(" pts")
				.append(held ? " (held)" : "")
				.append(upgrade ? " <font color='#6fd36f'>(+" + (d.points - t.points) + ")</font>" : "")
				.append("</font>");
		}
		if (!drops.isEmpty() && t.points > 0)
		{
			sb.append("<br><font color='#a5a5a5'><i>Grey drops wouldn't improve this tile.</i></font>");
		}
		return html(sb.toString());
	}

	/** Groups the sheet's item list by tile, highest points first. */
	private static Map<Integer, List<BingoModels.BingoItem>> itemsByTile(BingoModels.BingoState state)
	{
		Map<Integer, List<BingoModels.BingoItem>> map = new HashMap<>();
		if (state.items != null)
		{
			for (BingoModels.BingoItem i : state.items)
			{
				if (i.item != null)
				{
					map.computeIfAbsent(i.tile, k -> new ArrayList<>()).add(i);
				}
			}
		}
		map.values().forEach(list -> list.sort((a, b) -> Integer.compare(b.points, a.points)));
		return map;
	}

	private static String html(String s)
	{
		return "<html><body style='width:190px'>" + s + "</body></html>";
	}

	private static String esc(String s)
	{
		return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
