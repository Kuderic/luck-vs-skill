package com.pvmlogs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.Test;

/** T-318's trial C: the party's table on the screen. */
public class PartyMeterTest
{
	private static java.awt.Dimension draw(PanelSnapshot.PartyTab tab)
	{
		final Graphics2D g = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).createGraphics();
		return new PartyOverlay(null).draw(g, tab);
	}

	@Test
	public void theCells()
	{
		final PanelSnapshot.PartyTab t = SidePanelParty.party(PartyMeterExamples.maidenFive()).view(0);
		assertArrayEquals(new String[]{"Corvane Ashe", "742", "9.5", "11.3", "-16%"}, PartyOverlay.cells(t.row(14)));
		// Not sharing: estimated from the splats seen, with no expected.
		final PanelSnapshot.PartyRow wren = t.rows.stream().filter(r -> r.estimate).findFirst().get();
		assertArrayEquals(new String[]{"Wren", wren.dmg[0], wren.rateText, "", ""}, PartyOverlay.cells(wren));
	}

	@Test
	public void eachRowHasItsPictureOrItsColour()
	{
		final PanelSnapshot.PartyTab t = SidePanelParty.party(PartyMeterExamples.maidenFive()).view(0);
		for (long id : new long[]{SidePanelParty.YOU_ID, 11, 12})
		{
			assertNotNull(t.row(id).avatar);
		}
		assertNotNull(t.rows.stream().filter(r -> r.estimate).findFirst().get().avatar);
		final Graphics2D g = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).createGraphics();
		final int height = g.getFontMetrics().getHeight() + 4;
		// Corvane Ashe is fourth by DPS, two lines down for the title and the heads, and has no picture.
		assertEquals(t.row(14).colour.getRGB(), PartyOverlay.paint(g, t).getRGB(height / 2, 5 * height + height / 2));
	}

	@Test
	public void onlyWithSomeoneSharing()
	{
		final SidePanelParty.Input in = PartyMeterExamples.maidenFive();
		assertNotNull(draw(SidePanelParty.party(in).view(0)));
		in.members.removeIf(m -> !m.you);
		assertNull(draw(SidePanelParty.party(in).view(0)));
		assertNull(draw(null));
	}
}
