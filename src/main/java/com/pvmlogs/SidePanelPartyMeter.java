package com.pvmlogs;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Collections;
import java.util.List;
import java.util.function.LongConsumer;
import javax.swing.JComponent;

/**
 * T-125: the party's meter (on the Fight tab since T-176). One row a member, a bar behind each filled to its share of
 * the top member's damage in the member's colour with a solid edge, the player's own row bold and white, the group of
 * members not running Luck vs Skill (or {@code others}) last in grey. One component paints every row: a board change is
 * one repaint, never a layout, and a hover only repaints (T-046).
 * <p>
 * T-208 (Eric: "is there a way to show 3 numbers at the forefront ... dmg, luck, skill?"): every sharing member's row
 * shows all three at a glance, painted: the damage; luck as a mini track in its three strengths with the marker (white
 * after the fight, in its strength's ink live); skill as the grade chip after the fight where the grade is known (yours:
 * a member's isn't shared) and the Skill % otherwise, as the card has it. The share is the bar; DPS, share, luck's words
 * and skill are on the row's hover. The header's switch sorts the rows by damage, luck or skill.
 * <p>
 * T-216 (Eric: "The three numbers for dmg, luck, skill during the fight have no header"; "Do you think dps makes more
 * sense than dmg during a live fight?"): a header row over the columns, the switch's pick in its selected style; the
 * first column DPS live (yours the card's), damage after.
 * <p>
 * T-247 (edition D): {@code dmg exp luck} ({@code dps exp luck} live): each member's expected damage (expected DPS live)
 * beside their damage, and the rows sortable by it.
 */
final class SidePanelPartyMeter extends JComponent
{
	/** Between the value columns. */
	static final int GAP = 6;
	/** Left of the name: past the bar's edge. */
	static final int NAME_X = 6;

	private List<PanelSnapshot.PartyRow> rows = Collections.emptyList();
	/** T-208: the rows in the order shown: the members by the switch's figure, the group and listed rows after. */
	private List<PanelSnapshot.PartyRow> shown = Collections.emptyList();
	private SidePanelParty.Metric metric = SidePanelParty.Metric.DMG;
	/** T-216: your DPS as the card has it (T-200), and T-247 its expected DPS, live; null for none. */
	private String yourDps;
	private String yourExp;
	private int hover = -1;
	/** How many value columns the last paint fitted: the DPS column goes first where a name would be cut to nothing. */
	private int shownColumns;
	private int paints;
	/** Names the last paint had to cut, for the fit tests. */
	private int cutNames;

	SidePanelPartyMeter(LongConsumer onOpen)
	{
		setOpaque(false);
		final MouseAdapter mouse = new MouseAdapter()
		{
			@Override
			public void mouseMoved(MouseEvent e)
			{
				hover(rowAt(e.getY()));
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				hover(-1);
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
		// Each row says what it is on hover; the meter itself carries no tooltip until then.
		setToolTipText("");
	}

	/** New figures: a repaint; a layout only when the number of rows changed (the tab rebuilds for that anyway). */
	void set(List<PanelSnapshot.PartyRow> rows)
	{
		final boolean count = rows.size() != this.rows.size();
		final boolean header = header(rows) != header(this.rows);
		this.rows = rows;
		this.shown = order(rows, metric, yourRate());
		if (count || header)
		{
			revalidate();
		}
		repaint();
	}

	/** T-216: your DPS and expected DPS on your row live, the card's (T-200); null for the model's. A repaint. */
	void setYours(String dps, String exp)
	{
		if (!java.util.Objects.equals(dps, yourDps) || !java.util.Objects.equals(exp, yourExp))
		{
			yourDps = dps;
			yourExp = exp;
			shown = order(rows, metric, yourRate());
			repaint();
		}
	}

	/** T-216: whether the rows are the fight's live ones: the first column is DPS. */
	private boolean live()
	{
		for (PanelSnapshot.PartyRow r : rows)
		{
			if (r.live)
			{
				return true;
			}
		}
		return false;
	}

	/** T-216: the first column's figure on a row: DPS live (yours the card's), damage after. */
	String first(PanelSnapshot.PartyRow r)
	{
		return r.you && r.live && yourDps != null ? yourDps : r.first();
	}

	/** T-247: the expected column's figure: expected DPS live (yours the card's), expected damage after. */
	String exp(PanelSnapshot.PartyRow r)
	{
		return r.you && r.live && yourExp != null ? yourExp : r.exp();
	}

	/**
	 * T-216: the header's words, one a column: {@code dps exp luck} live, {@code dmg exp luck} after (T-238: no Skill
	 * column; T-247: expected).
	 */
	String[] headerWords()
	{
		final boolean live = live();
		return new String[]{SidePanelParty.Metric.DMG.word(live), SidePanelParty.Metric.EXP.word(live),
			SidePanelParty.Metric.LUCK.word(live)};
	}

	/** T-216: a header over the rows wherever there's a member's figures: not over members listed alone. */
	static boolean header(List<PanelSnapshot.PartyRow> rows)
	{
		for (PanelSnapshot.PartyRow r : rows)
		{
			if (!r.listed)
			{
				return true;
			}
		}
		return false;
	}

	static int headerHeight()
	{
		return SidePanelStyle.Type.SMALL.lineHeight() + 4;
	}

	private int top()
	{
		return header(rows) ? headerHeight() : 0;
	}

	/**
	 * T-208: the rows in the order shown. The members by {@code m}'s figure, highest first (damage; T-247 expected damage;
	 * luck's percentile), those without one after them, you first among equals; then the group, others and listed rows.
	 */
	static List<PanelSnapshot.PartyRow> order(List<PanelSnapshot.PartyRow> rows, SidePanelParty.Metric m)
	{
		return order(rows, m, Double.NaN);
	}

	/** T-216: your DPS as the card has it, for the live sort; NaN for none. */
	private double yourRate()
	{
		try
		{
			return yourDps == null ? Double.NaN : Double.parseDouble(yourDps);
		}
		catch (NumberFormatException e)
		{
			return Double.NaN;
		}
	}

	/** T-216: as {@link #order(List, SidePanelParty.Metric)}, live by DPS with yours at {@code yourRate} (NaN: the row's). */
	static List<PanelSnapshot.PartyRow> order(List<PanelSnapshot.PartyRow> rows, SidePanelParty.Metric m, double yourRate)
	{
		final List<PanelSnapshot.PartyRow> members = new java.util.ArrayList<>();
		final List<PanelSnapshot.PartyRow> rest = new java.util.ArrayList<>();
		for (PanelSnapshot.PartyRow r : rows)
		{
			(r.others ? rest : members).add(r);
		}
		if (m == SidePanelParty.Metric.DMG && !members.isEmpty() && members.get(0).live)
		{
			// T-216: live, by DPS, as the column shows.
			members.sort(java.util.Comparator.comparingDouble((PanelSnapshot.PartyRow r) -> -(r.you && !Double.isNaN(
				yourRate) ? yourRate : r.rate)));
		}
		else if (m != SidePanelParty.Metric.DMG)
		{
			// A stable sort: equals keep the damage order the model gave them. T-247: expected live by expected DPS.
			members.sort(java.util.Comparator.comparingDouble((PanelSnapshot.PartyRow r) ->
			{
				final double v = m == SidePanelParty.Metric.LUCK ? r.luckP : r.live ? r.expRate : r.expected;
				return Double.isNaN(v) || v < 0 ? Double.POSITIVE_INFINITY : -v;
			}));
		}
		members.addAll(rest);
		return members;
	}

	/** T-208: the rows as shown, for tests. */
	List<PanelSnapshot.PartyRow> shown()
	{
		return shown;
	}

	void setMetric(SidePanelParty.Metric metric)
	{
		if (this.metric != metric)
		{
			this.metric = metric;
			this.shown = order(rows, metric, yourRate());
			repaint();
		}
	}

	SidePanelParty.Metric metric()
	{
		return metric;
	}

	static int rowHeight()
	{
		return SidePanelStyle.Type.BODY.lineHeight() + 5;
	}

	private int rowAt(int y)
	{
		final int at = y - top();
		final int i = at / rowHeight();
		return at < 0 || i >= shown.size() ? -1 : i;
	}

	private void hover(int i)
	{
		if (i != hover)
		{
			hover = i;
			setCursor(i >= 0 && !shown.get(i).others ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : null);
			repaint();
		}
	}

	@Override
	public String getToolTipText(MouseEvent e)
	{
		final int i = rowAt(e.getY());
		if (i < 0)
		{
			return null;
		}
		final PanelSnapshot.PartyRow r = shown.get(i);
		if (r.others)
		{
			// T-167: others, others taken as members', or a member listed without figures: each says what it is.
			return SidePanelStyle.tip(r.tip != null ? r.tip : SidePanelParty.OTHERS_NOTE);
		}
		return SidePanelStyle.tip(rowTip(r, r.you && r.live ? yourDps : null));
	}

	/**
	 * T-208, T-216: what a member's row doesn't show: both figures, damage and DPS, its share, T-247 the expected of
	 * each, luck in words; {@code dps} yours from the card, null for the row's.
	 */
	static String rowTip(PanelSnapshot.PartyRow r, String dps)
	{
		final StringBuilder b = new StringBuilder();
		b.append(r.you ? "You" : r.name).append(": ").append(r.dmg[0]).append(" damage, ").append(r.dmg[2])
			.append(" of the party's, ").append(dps != null ? dps : r.dmg[1]).append(" dps").append(r.live ? " so far."
			: ".");
		if (!r.expText.isEmpty())
		{
			b.append("<br>Expected: ").append(r.expText).append(" damage, ").append(r.expRateText).append(" dps.");
		}
		if (!r.luckWords.isEmpty())
		{
			b.append("<br>Luck: ").append(r.luckWords).append(r.live ? " so far." : ".");
		}
		return b.toString();
	}

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(SidePanelStyle.CONTENT_WIDTH - 2 * SidePanelStyle.CARD_PAD_H, top() + rows.size()
			* rowHeight());
	}

	/** For tests: how many value columns fitted at the last paint, and how many paints there were. */
	int shownColumns()
	{
		return shownColumns;
	}

	int paints()
	{
		return paints;
	}

	int cutNames()
	{
		return cutNames;
	}

	@Override
	protected void paintComponent(Graphics g0)
	{
		paints++;
		if (rows.isEmpty())
		{
			return;
		}
		final Graphics2D g = (Graphics2D) g0.create();
		SidePanelStyle.textHints(g);
		lastTracks.clear();
		final int w = getWidth();
		final int rh = rowHeight();
		final Font body = SidePanelStyle.Type.BODY.font();
		final Font bold = SidePanelStyle.Type.TITLE.font();
		final Font small = SidePanelStyle.Type.SMALL.font();
		final FontMetrics fb = SidePanelStyle.metrics(g, body);
		final FontMetrics fs = SidePanelStyle.metrics(g, small);
		// T-208: figures on the right of each member's row: damage, T-247 expected damage and luck's mini track (T-238:
		// no skill), each column as wide as its widest; the group and others rows have their damage in the first column
		// alone.
		int dmgW = 0;
		int expW = 0;
		final boolean header = header(rows);
		final String[] words = headerWords();
		for (PanelSnapshot.PartyRow r : shown)
		{
			// T-216: the estimate rows' "~" figures are right-aligned in the column but don't widen it: their names take
			// what their own figure leaves.
			if (!r.listed && !r.others)
			{
				dmgW = Math.max(dmgW, fs.stringWidth(first(r)));
				expW = Math.max(expW, fs.stringWidth(exp(r)));
			}
		}
		dmgW = header ? Math.max(dmgW, fs.stringWidth(words[0]) + 2 * PILL_PAD) : dmgW;
		expW = header ? Math.max(expW, fs.stringWidth(words[1]) + 2 * PILL_PAD) : expW;
		final int trackW = TRACK_W;
		final int trackX = w - 3 - trackW;
		final int expRight = trackX - GAP;
		final int dmgRight = expRight - expW - GAP;
		final int right = w - dmgRight + dmgW;
		// T-128: with any Discord picture on the board, every member's row keeps a picture's room, so names line up.
		final boolean pictures = anyPicture();
		final int picture = pictures ? pictureSize() : 0;
		final int nameX = NAME_X + (pictures ? picture + 4 : 0);
		shownColumns = 3;
		final int nameRoom = w - nameX - right - 4;
		cutNames = 0;
		final int smallBase = (rh + fs.getAscent() - fs.getDescent()) / 2;
		final int bodyBase = (rh + fb.getAscent() - fb.getDescent()) / 2;
		final int top = header ? headerHeight() : 0;
		if (header)
		{
			// T-216: the header, each word over its column's centre; the switch's pick in its selected style.
			final int[] centre = {dmgRight - dmgW / 2, expRight - expW / 2, trackX + trackW / 2};
			g.setFont(small);
			headerBoxes.clear();
			for (int c = 0; c < words.length; c++)
			{
				final int ww = fs.stringWidth(words[c]);
				final int x = Math.min(w - ww - PILL_PAD, centre[c] - ww / 2);
				final boolean picked = c == metric.ordinal();
				final java.awt.Rectangle box = new java.awt.Rectangle(x - PILL_PAD, 0, ww + 2 * PILL_PAD, headerHeight() - 2);
				if (picked)
				{
					g.setColor(SidePanelStyle.SEGMENT_ON);
					g.fillRoundRect(box.x, box.y, box.width, box.height, 6, 6);
				}
				g.setColor(picked ? SidePanelStyle.VALUE : SidePanelStyle.SECONDARY);
				g.drawString(words[c], x, (headerHeight() - 2 + fs.getAscent() - fs.getDescent()) / 2);
				headerBoxes.add(box);
			}
		}
		for (int i = 0; i < shown.size(); i++)
		{
			final PanelSnapshot.PartyRow r = shown.get(i);
			final int y = top + i * rh;
			final boolean muted = r.others && !r.person() || r.left;
			// The bar behind the row: the member's colour dimmed under the text, a solid edge on the left.
			g.setColor(SidePanelStyle.alpha(r.colour, r.left ? 0.18 : r.you ? 0.30 : r.others ? 0.45 : 0.42));
			g.fillRect(0, y + 1, (int) Math.round(w * r.fill), rh - 2);
			g.setColor(r.left ? SidePanelStyle.alpha(r.colour, 0.5) : r.colour);
			g.fillRect(0, y + 1, 2, rh - 2);
			if (i == hover && !r.others)
			{
				g.setColor(SidePanelStyle.alpha(SidePanelStyle.VALUE, 0.45));
				g.drawRect(0, y + 1, w - 1, rh - 3);
			}
			g.setFont(r.you ? bold : body);
			final FontMetrics fn = SidePanelStyle.metrics(g, r.you ? bold : body);
			g.setColor(muted ? SidePanelStyle.MUTED : r.you ? SidePanelStyle.VALUE : SidePanelStyle.BODY);
			final String name = r.name + (r.left ? " (left)" : "");
			// T-167: a listed member's row has no values: the name and its hint take the row. T-208: the group's row has its
			// damage alone, in the damage column, so its name has the same room as a member's.
			final int room = r.listed ? w - nameX - 3 : r.others ? Math.min(nameRoom + dmgW, dmgRight - nameX - 4
				- fs.stringWidth(first(r))) : nameRoom;
			final String shownName = cut(name, fn, room);
			cutNames += shownName.equals(name) ? 0 : 1;
			g.drawString(shownName, nameX, y + bodyBase);
			if (r.hint != null && shownName.equals(name))
			{
				// T-167: muted after the name, its shorter form where it doesn't fit; never cut, and never at the name's cost.
				g.setFont(small);
				final int x0 = nameX + fn.stringWidth(name) + fs.stringWidth(" ");
				final String hint = fit(r.hint, r.hintShort, fs, room - (x0 - nameX));
				if (!hint.isEmpty())
				{
					g.setColor(SidePanelStyle.MUTED);
					g.drawString(hint, x0, y + smallBase);
				}
				lastHints.put(r.id, hint);
			}
			if (pictures && r.person())
			{
				picture(g, r, NAME_X - 1, y + (rh - picture) / 2, picture);
			}
			if (r.listed)
			{
				continue;
			}
			g.setFont(small);
			g.setColor(muted || r.others ? SidePanelStyle.MUTED : SidePanelStyle.VALUE);
			final String first = first(r);
			g.drawString(first, dmgRight - fs.stringWidth(first), y + smallBase);
			lastFirsts.put(r.id, first);
			if (r.others)
			{
				continue;
			}
			// T-247: the expected figure, a step quieter than the damage beside it.
			final String exp = exp(r);
			g.setColor(muted ? SidePanelStyle.MUTED : SidePanelStyle.BODY);
			g.drawString(exp, expRight - fs.stringWidth(exp), y + smallBase);
			lastExps.put(r.id, exp);
			// Luck: the mini track in its three strengths, the marker where luck sits.
			if (!Double.isNaN(r.luckP))
			{
				miniTrack(g, trackX, y + rh / 2 - 2, trackW, r.luckP, r.live ? SidePanelModel.luckInk(r.luckP)
					: SidePanelStyle.VALUE, r.left);
				lastTracks.put(r.id, new java.awt.Rectangle(trackX, y + rh / 2 - 2, trackW, 4));
			}
		}
		g.dispose();
	}

	/** T-216: the room either side of the header's picked word. */
	static final int PILL_PAD = 3;
	/** T-216: the header's words' boxes and each row's first figure at the last paint, for tests. */
	private final List<java.awt.Rectangle> headerBoxes = new java.util.ArrayList<>();
	private final java.util.Map<Long, String> lastFirsts = new java.util.HashMap<>();

	List<java.awt.Rectangle> headerBoxes()
	{
		return new java.util.ArrayList<>(headerBoxes);
	}

	String lastFirst(long id)
	{
		return lastFirsts.get(id);
	}

	/** T-247: each row's expected figure at the last paint, for tests. */
	private final java.util.Map<Long, String> lastExps = new java.util.HashMap<>();

	String lastExp(long id)
	{
		return lastExps.get(id);
	}

	/** T-208: luck's mini track, as Luck's folded summary has it: three strengths, the marker 2 px over and under. */
	static final int TRACK_W = 28;

	private static void miniTrack(Graphics2D g, int x, int y, int w, double p, Color marker, boolean muted)
	{
		final int a = x + w / 4;
		final int b = x + w * 3 / 4;
		final float alpha = muted ? 0.5f : 1f;
		g.setColor(SidePanelStyle.alpha(SidePanelStyle.LUCK_TRACK_DIM, alpha));
		g.fillRect(x, y, a - x, 4);
		g.setColor(SidePanelStyle.alpha(SidePanelStyle.LUCK_TRACK_NORMAL, alpha));
		g.fillRect(a, y, b - a, 4);
		g.setColor(SidePanelStyle.alpha(SidePanelStyle.LUCK_TRACK_BRIGHT, alpha));
		g.fillRect(b, y, x + w - b, 4);
		final int mx = x + (int) Math.round(Math.max(0, Math.min(1, p)) * (w - 2));
		g.setColor(marker);
		g.fillRect(mx, y - 2, 2, 8);
	}

	/** T-208: each member's row's luck track at the last paint, by id, for tests. */
	private final java.util.Map<Long, java.awt.Rectangle> lastTracks = new java.util.HashMap<>();

	java.awt.Rectangle lastTrack(long id)
	{
		return lastTracks.get(id);
	}

	/** T-128: a round picture beside the name, its height a row's less a margin. */
	static int pictureSize()
	{
		return Math.max(8, rowHeight() - 6);
	}

	private boolean anyPicture()
	{
		for (PanelSnapshot.PartyRow r : rows)
		{
			if (r.avatar != null)
			{
				return true;
			}
		}
		return false;
	}

	/** T-128: pictures scaled to the size drawn at, once per picture and size (the Discord plugin's are 256 px or so). */
	private final java.util.Map<java.awt.image.BufferedImage, java.awt.image.BufferedImage> scaled =
		new java.util.WeakHashMap<>();
	private int scaledFor;

	/** The member's picture in a circle, or their colour as a round swatch without one. */
	private void picture(Graphics2D g, PanelSnapshot.PartyRow r, int x, int y, int size)
	{
		final Graphics2D c = (Graphics2D) g.create();
		c.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		if (r.avatar == null)
		{
			c.setColor(r.left ? SidePanelStyle.alpha(r.colour, 0.5) : r.colour);
			c.fillOval(x, y, size, size);
			c.dispose();
			return;
		}
		// Scaled to the pixels it lands on, so it's sharp at 2× too.
		final int px = (int) Math.round(size * Math.max(1, g.getTransform().getScaleX()));
		if (px != scaledFor)
		{
			scaled.clear();
			scaledFor = px;
		}
		final java.awt.image.BufferedImage img = scaled.computeIfAbsent(r.avatar, a -> scale(a, px));
		c.setClip(new java.awt.geom.Ellipse2D.Double(x, y, size, size));
		c.drawImage(img, x, y, size, size, null);
		c.setClip(null);
		c.dispose();
	}

	/** A picture scaled to {@code px} square, smoothly. */
	static java.awt.image.BufferedImage scale(java.awt.image.BufferedImage src, int px)
	{
		final java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(px, px,
			java.awt.image.BufferedImage.TYPE_INT_ARGB);
		final Graphics2D g = out.createGraphics();
		g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
			java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
		g.drawImage(src, 0, 0, px, px, null);
		g.dispose();
		return out;
	}

	/** T-167: the hint each row drew at the last paint, by id, for the fit tests; empty where none fitted. */
	private final java.util.Map<Long, String> lastHints = new java.util.HashMap<>();

	String lastHint(long id)
	{
		return lastHints.get(id);
	}

	/** T-167: {@code hint}, or the first of its shorter forms that fits {@code room}; empty where none does. */
	static String fit(String hint, List<String> shorter, FontMetrics f, int room)
	{
		if (f.stringWidth(hint) <= room)
		{
			return hint;
		}
		for (String s : shorter)
		{
			if (f.stringWidth(s) <= room)
			{
				return s;
			}
		}
		return "";
	}

	/** The name cut with LedgerRows' mark to what the columns leave. */
	static String cut(String s, FontMetrics f, int room)
	{
		if (f.stringWidth(s) <= room)
		{
			return s;
		}
		String t = s;
		while (t.length() > 1 && f.stringWidth(t + LedgerRows.CUT) > room)
		{
			t = t.substring(0, t.length() - 1);
		}
		return t + LedgerRows.CUT;
	}
}
