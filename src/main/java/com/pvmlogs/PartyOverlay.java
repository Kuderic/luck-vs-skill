package com.pvmlogs;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * T-318, trial B: the party on the screen in a box of its own, dragged apart from the DPS box: you and each sharing
 * member, most DPS first, with DPS and expected DPS. The rows are the side panel's party ({@link
 * PvmPerformancePanel#meter}), on its switch's side; their text is made when those change, not each frame.
 */
class PartyOverlay extends OverlayPanel
{
	final PvmPerformancePlugin plugin;
	final LoadoutOverlay.OncePerKey<LoadoutOverlay.Lines> lines = new LoadoutOverlay.OncePerKey<>();

	@Inject
	PartyOverlay(PvmPerformancePlugin plugin)
	{
		this.plugin = plugin;
		setPosition(OverlayPosition.TOP_LEFT);
		panelComponent.setGap(new Point(0, 4));
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		return draw(graphics, plugin.panel == null ? null : plugin.panel.meter());
	}

	Dimension draw(Graphics2D graphics, PanelSnapshot.PartyTab tab)
	{
		LoadoutOverlay.Lines built = lines.get(Arrays.asList(tab, graphics.getFont(),
			LoadoutOverlay.savedWidth(getPreferredSize())), () -> LoadoutOverlay.lines(graphics, rows(tab),
			getPreferredSize()));
		if (built == null)
		{
			return null;
		}
		panelComponent.getChildren().clear();
		panelComponent.getChildren().addAll(built.components);
		panelComponent.setPreferredSize(new Dimension(built.width, 0));
		Dimension size = super.render(graphics);
		double top = 0;
		for (PanelSnapshot.PartyRow r : members(tab))
		{
			top = Math.max(top, Math.max(r.rate, r.expRate));
		}
		int i = 1;
		for (PanelSnapshot.PartyRow r : members(tab))
		{
			bar(graphics, built.components.get(i++).getBounds(), r.rate / top, r.expRate / top);
		}
		return size;
	}

	/**
	 * Under a member's line, actual against expected, all to one scale: grey as far as both go, then blue for the DPS over
	 * what was expected, or orange for what was expected and hasn't come.
	 */
	static void bar(Graphics2D graphics, Rectangle line, double actual, double expected)
	{
		int both = (int) (line.width * Math.min(actual, expected));
		graphics.setColor(Color.LIGHT_GRAY);
		graphics.fillRect(line.x, line.y + line.height, both, 2);
		graphics.setColor(new Color((actual > expected ? LedgerRows.Colour.BETTER : LedgerRows.Colour.COST).rgb));
		graphics.fillRect(line.x + both, line.y + line.height, (int) (line.width * Math.max(actual, expected)) - both, 2);
	}

	/** You and the sharing members, most DPS first; none with no one else sharing on this fight. */
	static List<PanelSnapshot.PartyRow> members(PanelSnapshot.PartyTab tab)
	{
		List<PanelSnapshot.PartyRow> out = new ArrayList<>();
		if (tab != null && tab.sharing)
		{
			out.addAll(tab.rows);
			out.removeIf(r -> r.others || r.estimate);
			out.sort(Comparator.comparingDouble(r -> -r.rate));
		}
		return out.size() < 2 ? new ArrayList<>() : out;
	}

	/** Each of {@link #members}'s line, under the heading. */
	static List<LoadoutOverlay.Row> rows(PanelSnapshot.PartyTab tab)
	{
		List<LoadoutOverlay.Row> rows = new ArrayList<>();
		for (PanelSnapshot.PartyRow r : members(tab))
		{
			rows.add(new LoadoutOverlay.Row(r.name, r.rateText + " / " + r.expRateText, LoadoutOverlay.FontRole.DETAIL,
				LoadoutOverlay.FontRole.DETAIL, LedgerRows.Colour.NEUTRAL, LedgerRows.Colour.NEUTRAL, r.name));
		}
		if (!rows.isEmpty())
		{
			rows.add(0, LoadoutOverlay.main("Party" + tab.side, "dps / exp"));
		}
		return rows;
	}
}
