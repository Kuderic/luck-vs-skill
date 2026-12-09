package com.pvmlogs;

import java.util.Arrays;
import javax.swing.JComponent;
import org.junit.Test;
import static org.junit.Assert.assertNull;

/**
 * T-112 item 5: Details and Damage taken in groups under subheadings, Eric's pick (07:45): layout A, rows set in under a
 * muted subheading. An empty group goes, a group of one row is that row with no subheading, one group alone needs no
 * subheading, and nothing is lost but Details' eating and mechanics, which Where the time went already has.
 */
public class SidePanelGroupingTest
{
	private static PanelSnapshot.Row row(String left, String right)
	{
		return new PanelSnapshot.Row(PanelSnapshot.Text.small(left, SidePanelStyle.BODY), PanelSnapshot.Text.NONE,
			PanelSnapshot.Text.small(right, SidePanelStyle.BODY));
	}

	private static PanelSnapshot.Row row(String left, String right, String tooltip)
	{
		return new PanelSnapshot.Row(PanelSnapshot.Text.small(left, SidePanelStyle.BODY), PanelSnapshot.Text.NONE,
			PanelSnapshot.Text.small(right, SidePanelStyle.BODY), tooltip);
	}

	@Test
	public void rowsWithoutGroupsHaveNoBorder()
	{
		final SidePanelParts.RowsCard card = new SidePanelParts.RowsCard(Arrays.asList(row("hits", "21"),
			row("biggest hit", "31")), 5);
		assertNull(((JComponent) card.getComponent(0)).getBorder());
		assertNull(((JComponent) card.getComponent(1)).getBorder());
	}
}
