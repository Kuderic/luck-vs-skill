package com.pvmlogs;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * T-230 (Eric, 2026-12-06: "Timeline should be minimizable under damage in the sidebar, some users wont like the moving
 * timeline in live fights"): the {@code Timeline} subhead inside Damage's card (and Party's), which folds the chart under
 * it on its own. A click anywhere on its row folds or opens it; a small painted chevron beside the title says which, as
 * a section's does. Folded, the row stays on the card and the chart, its ends and its legend go; open by default.
 * Remembered under its own key ({@link #DAMAGE}, {@link #PARTY}), not the old sections' {@code chart} and
 * {@code partyChart}, which open their section through the panel's MERGED. Swing's thread only.
 */
final class SidePanelTimelineFold extends JPanel
{
	/** The fold keys: Damage's Timeline (yours, and a member's under theirs), and Party's. */
	static final String DAMAGE = "timeline";
	static final String PARTY = "partyTimeline";
	static final String HIDE_TIP = "Click to hide the timeline";
	static final String SHOW_TIP = "Click to show the timeline";

	private final String key;
	private final SidePanelSection.Folds folds;
	private final SidePanelSection.Chevron chevron = new SidePanelSection.Chevron(5, SidePanelStyle.Type.SMALL);
	private final List<JComponent> body = new ArrayList<>();
	private Runnable onOpen;
	private boolean folded;
	/** For tests: the times it folded or opened. */
	private int toggles;

	SidePanelTimelineFold(String key, SidePanelSection.Folds folds)
	{
		super(new BorderLayout(4, 0));
		this.key = key;
		this.folds = folds;
		setOpaque(false);
		final JComponent title = SidePanelFightTab.subhead(SidePanelFightTab.TIMELINE, null);
		add(chevron, BorderLayout.WEST);
		add(title, BorderLayout.CENTER);
		folded = folds != null && folds.isFolded(key);
		chevron.folded = folded;
		// The whole row is the click target; the title and the chevron have no listener of their own, so the row gets it.
		addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				toggle();
			}
		});
		for (JComponent c : new JComponent[]{this, chevron, title})
		{
			c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		}
		tip();
	}

	/** The parts it folds away (the chart, its ends and its legend); shown or hidden with it from now on. */
	void body(JComponent... parts)
	{
		for (JComponent c : parts)
		{
			body.add(c);
			c.setVisible(!folded);
		}
	}

	/** Run when it opens: brings the chart up to the last snapshot, which it skipped while folded. */
	void onOpen(Runnable r)
	{
		onOpen = r;
	}

	boolean folded()
	{
		return folded;
	}

	int toggles()
	{
		return toggles;
	}

	/** A click: fold or open, remember it, and lay the card out once. */
	void toggle()
	{
		folded = !folded;
		toggles++;
		if (folds != null)
		{
			folds.setFolded(key, folded);
		}
		chevron.folded = folded;
		chevron.repaint();
		for (JComponent c : body)
		{
			c.setVisible(!folded);
		}
		tip();
		if (!folded && onOpen != null)
		{
			onOpen.run();
		}
		SidePanelParts.relayout(this);
	}

	private void tip()
	{
		setToolTipText(SidePanelStyle.tip(folded ? SHOW_TIP : HIDE_TIP));
	}
}
