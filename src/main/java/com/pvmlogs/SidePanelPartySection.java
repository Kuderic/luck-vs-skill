package com.pvmlogs;

import javax.swing.JPanel;

/**
 * T-176 (Eric, 2026-11-05: "rework the party tab to just be part of the fight tab and remove the party tab, since the two
 * are very similar"): the party on the Fight tab. Before T-176 this was the Party tab (T-125, T-130, T-132, T-167, T-169):
 * the switch, the title, the meter, the party's Damage over time, then a member's heading and their Fight panels. The
 * Fight tab has its own switch, title and panels, so what's left is {@link #top()}: the Party section ({@code party}),
 * the meter after the title; out of a fight, the party's line and the members listed (T-167). T-238 (edition D): no
 * party chart and no member click-in. T-247: the rows' expected damage, and a sort by it. Out of a party nothing is shown and nothing is reserved. The block is built only
 * when its structure changes (members, the board's shape); otherwise the meter repaints and texts are set in place.
 */
final class SidePanelPartySection
{
	/**
	 * T-176: the sections' ids, as the Party tab had them, so saved folds carry. T-205: {@code partyChart} isn't a section
	 * any more; its key opens Party.
	 */
	static final String PARTY = "party";
	static final String PARTY_CHART = "partyChart";

	private final SidePanelSection.Folds folds;

	private PanelSnapshot.PartyTab shown;
	private String builtFor;
	private SidePanelParty.Metric metric = SidePanelParty.Metric.DMG;
	private int rebuilds;

	/** T-176: the block the Fight tab places. Its children are built here; the panel itself is kept. */
	private final JPanel top = new JPanel(new SidePanelStack(SidePanelStyle.BLOCK_GAP));

	// The current components, for updates in place.
	private SidePanelParts.Line header;
	private SidePanelPartyMeter meter;
	/** T-208: the "not in this fight" line under the meter; null without one. */
	private SidePanelParts.Line awayLine;
	/** T-216: your DPS from your live card, and T-247 its expected DPS; null after the fight. */
	private String yourDps;
	private String yourExp;
	private MetricSwitch words;

	SidePanelPartySection(SidePanelFightTab.Actions actions, SidePanelSection.Folds folds)
	{
		this.folds = folds;
		top.setOpaque(false);
	}

	/**
	 * T-176: shows the party's snapshot; null keeps what's shown (no party read this time). Called before the Fight tab
	 * takes its own snapshot, which asks {@link #placement()} where these blocks go.
	 */
	void apply(PanelSnapshot.PartyTab t)
	{
		if (t == null)
		{
			return;
		}
		shown = t;
		if (!shows(t))
		{
			// Out of a party, or nobody but you: nothing on the Fight tab, nothing kept.
			if (builtFor != null)
			{
				clear();
			}
			return;
		}
		final String structure = t.structure();
		if (!structure.equals(builtFor))
		{
			build(t);
			builtFor = structure;
		}
		else
		{
			update(t);
		}
	}

	/** T-176: whether the Fight tab shows the party: a meter (someone sharing, or members listed, T-167) or members listed. */
	static boolean shows(PanelSnapshot.PartyTab t)
	{
		return t != null && (t.sharing || !t.rows.isEmpty());
	}

	/** T-176: where the Fight tab puts the block, as a key for its structure: empty out of a party, {@code |party} in one. */
	String placement()
	{
		return shows(shown) ? "|party" : "";
	}

	/** T-176: the party's block, after the title. */
	JPanel top()
	{
		return top;
	}

	/** Built again in the panel's new text settings (T-053). */
	void restyle()
	{
		builtFor = null;
		if (shown != null)
		{
			apply(shown);
		}
	}

	private void clear()
	{
		builtFor = null;
		top.removeAll();
		header = null;
		meter = null;
		awayLine = null;
		words = null;
	}

	void pick(SidePanelParty.Metric m)
	{
		metric = m;
		if (meter != null)
		{
			meter.setMetric(m);
		}
		if (words != null)
		{
			words.set(m);
		}
	}

	SidePanelParty.Metric metric()
	{
		return metric;
	}

	/** For tests (T-046): how many times the party's block was built. */
	int rebuilds()
	{
		return rebuilds;
	}

	SidePanelPartyMeter meter()
	{
		return meter;
	}

	private void build(PanelSnapshot.PartyTab t)
	{
		rebuilds++;
		top.removeAll();
		header = null;
		meter = null;
		awayLine = null;
		words = null;
		if (!t.sharing)
		{
			// Before a fight of yours is on show: the party's line, the members listed by name and picture (T-167).
			final JPanel card = SidePanelParts.card(t.rows.isEmpty() ? 0 : 5);
			card.add(new SidePanelParts.Paragraph(t.empty, SidePanelStyle.MUTED, SidePanelStyle.Type.SMALL,
				SidePanelStyle.CONTENT_WIDTH - 14));
			if (!t.rows.isEmpty())
			{
				meter = new SidePanelPartyMeter(id ->
				{
				});
				meter.set(t.rows);
				card.add(meter);
			}
			top.add(new SidePanelSection(PARTY, "Party", PanelSnapshot.Text.NONE, card, folds));
			top.revalidate();
			top.repaint();
			return;
		}
		meterSection(t);
		top.revalidate();
		top.repaint();
	}

	/**
	 * T-205: one Party section: the party's DPS, the meter and the others' note on one card ({@code partyChart}'s old
	 * fold key opens Party through the panel's MERGED).
	 */
	private void meterSection(PanelSnapshot.PartyTab t)
	{
		final JPanel card = SidePanelParts.card(5);
		// T-132: the room's name and clock are the Fight tab's title, above: the party's DPS alone here.
		header = new SidePanelParts.Line(PanelSnapshot.Text.small(t.partyDps, SidePanelStyle.SECONDARY),
			PanelSnapshot.Text.NONE);
		header.setTip(t.where + " · " + headerRight(t));
		card.add(header);
		meter = new SidePanelPartyMeter(id ->
		{
		});
		meter.setMetric(metric);
		meter.setYours(yourDps, yourExp);
		meter.set(t.rows);
		card.add(meter);
		// T-208: who wasn't in the fight, set apart in one muted line; their names on its hover.
		if (t.away != null)
		{
			awayLine = new SidePanelParts.Line(PanelSnapshot.Text.small(t.away, SidePanelStyle.MUTED),
				PanelSnapshot.Text.NONE);
			awayLine.setTip(t.awayTip);
			card.add(awayLine);
		}
		final SidePanelSection section = new SidePanelSection(PARTY, "Party", PanelSnapshot.Text.NONE, card, folds);
		// T-216: live too, its first word "dps" as the column's: the sort follows it.
		words = new MetricSwitch(metric, !t.after, this::pick);
		section.setHintComponent(words);
		top.add(section);
	}

	private void update(PanelSnapshot.PartyTab t)
	{
		if (!t.sharing)
		{
			// T-167: a listed member's new name or picture: a repaint.
			if (meter != null)
			{
				meter.set(t.rows);
			}
			return;
		}
		if (header != null)
		{
			header.set(PanelSnapshot.Text.small(t.partyDps, SidePanelStyle.SECONDARY), null, PanelSnapshot.Text.NONE);
			header.setTip(t.where + " · " + headerRight(t));
		}
		if (meter != null)
		{
			meter.set(t.rows);
		}
		if (awayLine != null && t.away != null)
		{
			awayLine.set(PanelSnapshot.Text.small(t.away, SidePanelStyle.MUTED), null, PanelSnapshot.Text.NONE);
			awayLine.setTip(t.awayTip);
		}
	}

	/**
	 * T-216: your kill card: live, your row's DPS is the card's (T-200), and T-247 its expected DPS. Null, or after the
	 * fight, for none. A repaint.
	 */
	void setYours(PanelSnapshot.KillCard card)
	{
		yourDps = card == null || !card.live ? null : card.dps;
		yourExp = card == null || !card.live ? null : card.expDps;
		if (meter != null)
		{
			meter.setYours(yourDps, yourExp);
		}
	}

	/** T-208: the "not in this fight" line, for tests; null without one. */
	SidePanelParts.Line awayLine()
	{
		return awayLine;
	}

	/** The header's right: the clock and the party's DPS, {@code 2:09 · party 79.1 dps}. */
	static String headerRight(PanelSnapshot.PartyTab t)
	{
		return t.clock + " · " + t.partyDps;
	}

	/**
	 * The meter's {@code dmg · exp · luck} ({@code dps · exp · luck} live, T-216), as the Damage card's switch: the
	 * picked word bright, a click picks. T-238: no skill. T-247: expected, to rank the party without luck.
	 */
	static final class MetricSwitch extends SidePanelFightTab.Segmented
	{
		static final String[] TIPS = {"Sort the rows by damage", "Sort the rows by expected damage: who did the most "
			+ "without luck", "Sort the rows by luck"};
		static final String[] LIVE_TIPS = {"Sort the rows by DPS", "Sort the rows by expected DPS: who is doing the most "
			+ "without luck", "Sort the rows by luck"};

		MetricSwitch(SidePanelParty.Metric picked, java.util.function.Consumer<SidePanelParty.Metric> onPick)
		{
			this(picked, false, onPick);
		}

		MetricSwitch(SidePanelParty.Metric picked, boolean live, java.util.function.Consumer<SidePanelParty.Metric> onPick)
		{
			super(labels(live), live ? LIVE_TIPS : TIPS, Math.min(picked.ordinal(), TIPS.length - 1), i -> onPick.accept(
				SidePanelParty.Metric.values()[i]));
		}

		private static String[] labels(boolean live)
		{
			return new String[]{SidePanelParty.Metric.DMG.word(live), SidePanelParty.Metric.EXP.word(live),
				SidePanelParty.Metric.LUCK.word(live)};
		}

		void set(SidePanelParty.Metric m)
		{
			set(Math.min(m.ordinal(), TIPS.length - 1), null);
		}
	}
}
