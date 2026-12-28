package com.pvmlogs;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * T-318, trial B: the party on the screen in a box of its own, dragged apart from the DPS box: you and each sharing
 * member, most damage first, with DPS and expected DPS. The rows are the side panel's party ({@link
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
		return super.render(graphics);
	}

	/**
	 * A line for you and each sharing member under the heading; none with no one else sharing on this fight. A member not
	 * running Luck vs Skill has no figures of their own, so no line.
	 */
	static List<LoadoutOverlay.Row> rows(PanelSnapshot.PartyTab tab)
	{
		List<LoadoutOverlay.Row> rows = new ArrayList<>();
		if (tab == null || !tab.sharing)
		{
			return rows;
		}
		rows.add(LoadoutOverlay.main("Party" + tab.side, "dps / exp"));
		for (PanelSnapshot.PartyRow r : tab.rows)
		{
			if (!r.others && !r.estimate)
			{
				rows.add(new LoadoutOverlay.Row(r.name, r.rateText + " / " + r.expRateText, LoadoutOverlay.FontRole.DETAIL,
					LoadoutOverlay.FontRole.DETAIL, LedgerRows.Colour.NEUTRAL, LedgerRows.Colour.NEUTRAL, r.name));
			}
		}
		if (rows.size() < 3)
		{
			rows.clear();
		}
		return rows;
	}
}
