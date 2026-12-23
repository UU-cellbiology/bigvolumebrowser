/*-
 * #%L
 * browsing large volumetric data
 * %%
 * Copyright (C) 2025 - 2026 Cell Biology, Neurobiology and Biophysics Department of Utrecht University.
 * %%
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 * 
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * #L%
 */
package bvb.gui;

import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.function.IntConsumer;

import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;

import ij.Prefs;

import bvb.core.BVBSettings;
import bvb.core.BigVolumeBrowser;
import bvb.picking.VolumePicker;

/**
 * "Click in 3D" card: how a click on the viewer becomes a point in a volume
 * (used by {@link BigVolumeBrowser#pickVolume}). One options button with a menu in four sections, 
 * as in SNT's BVV viewer, and a line summing up the current choice.
 */
public class ClickIn3DPanel extends JPanel
{
	private static final long serialVersionUID = 1L;

	final BigVolumeBrowser bvb;
	
	final JLabel summary = new JLabel();
	
	/** half sizes of the click area, screen pixels **/
	static final int [] AREAS = { 0, 5, 10 };
	
	static final String [] AREA_NAMES = { "Precise (1 px)", "Normal (11 px)", "Wide (21 px)" };
	
	/** snap radii, voxels **/
	static final int [] SNAPS = { 0, 3, 6 };
	
	static final String [] SNAP_NAMES = { "Off", "Within 3 voxels", "Within 6 voxels" };

	public ClickIn3DPanel(final BigVolumeBrowser bvb_)
	{
		super( new GridBagLayout() );
		bvb = bvb_;
		
		final JPopupMenu menu = buildMenu();
		final JButton options = new JButton( new ImageIcon( getClass().getResource( BVBSettings.sIconPath + BVBSettings.sUITheme + "click3d.png" ) ) );
		options.setToolTipText( "<html>How a click on the viewer lands in a volume:<br>"
				+ "which volume, how forgiving the click is, whether it snaps<br>"
				+ "to the brightest voxel nearby, and precise or fast search.</html>" );
		options.addActionListener( e -> menu.show( options, 0, options.getHeight() ) );
		
		final GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets( 4, 4, 4, 4 );
		c.anchor = GridBagConstraints.WEST;
		add( options, c );
		c.gridx = 1;
		c.weightx = 1.0;
		c.fill = GridBagConstraints.HORIZONTAL;
		add( summary, c );
		updateSummary();
	}
	
	private JPopupMenu buildMenu()
	{
		final VolumePicker picker = bvb.getVolumePicker();
		final JPopupMenu menu = new JPopupMenu();
		
		section( menu, "Land on:", 
				new String[] { "Closest visible volume", "Selected volume (closest if none is selected)" },
				picker.isSelectedOnly() ? 1 : 0,
				i -> 
				{
					picker.setSelectedOnly( i == 1 );
					BVBSettings.bClickSelectedOnly = i == 1;
					Prefs.set( "BVB.bClickSelectedOnly", BVBSettings.bClickSelectedOnly );
				});
		menu.addSeparator();
		section( menu, "Click area:", AREA_NAMES, indexOf( AREAS, picker.getHalfWindow() ),
				i -> 
				{
					picker.setHalfWindow( AREAS[i] );
					BVBSettings.nClickHalfArea = AREAS[i];
					Prefs.set( "BVB.nClickHalfArea", AREAS[i] );
				});
		menu.addSeparator();
		section( menu, "Snap to brightest voxel:", SNAP_NAMES, indexOf( SNAPS, picker.getRefineRadius() ),
				i -> 
				{
					picker.setRefineRadius( SNAPS[i] );
					BVBSettings.nClickSnapRadius = SNAPS[i];
					Prefs.set( "BVB.nClickSnapRadius", SNAPS[i] );
				});
		menu.addSeparator();
		section( menu, "Speed:", 
				new String[] { "Precise (full resolution)", "Fast (big data: coarse, then refine)" },
				picker.getLevel() == VolumePicker.LEVEL_FAST ? 1 : 0,
				i -> 
				{
					picker.setLevel( i == 1 ? VolumePicker.LEVEL_FAST : 0 );
					BVBSettings.bClickFast = i == 1;
					Prefs.set( "BVB.bClickFast", BVBSettings.bClickFast );
				});
		return menu;
	}
	
	/** a section of the menu: a header and a group of choices, one selected **/
	private void section(final JPopupMenu menu, final String title, final String [] choices, final int selected, final IntConsumer onChoice)
	{
		menu.add( header( title ) );
		final ButtonGroup group = new ButtonGroup();
		for(int i = 0; i < choices.length; i++)
		{
			final int index = i;
			final JRadioButtonMenuItem item = new JRadioButtonMenuItem( choices[i], i == selected );
			item.addActionListener( e -> 
			{
				onChoice.accept( index );
				updateSummary();
			});
			group.add( item );
			menu.add( item );
		}
	}
	
	private static JLabel header(final String title)
	{
		final JLabel label = new JLabel( title );
		label.setFont( label.getFont().deriveFont( Font.PLAIN, label.getFont().getSize2D() - 1f ) );
		label.setForeground( UIManager.getColor( "Label.disabledForeground" ) );
		label.setBorder( new EmptyBorder( 4, 8, 2, 8 ) );
		return label;
	}
	
	/** two lines: volume and click area, snap and speed **/
	void updateSummary()
	{
		final VolumePicker picker = bvb.getVolumePicker();
		final int area = 2 * picker.getHalfWindow() + 1;
		summary.setText( "<html>" + (picker.isSelectedOnly() ? "Selected volume" : "Closest volume") 
				+ " · " + area + " px area<br>"
				+ (picker.getRefineRadius() == 0 ? "No snap" : "Snap " + picker.getRefineRadius() + " voxels")
				+ " · " + (picker.getLevel() == VolumePicker.LEVEL_FAST ? "fast" : "precise") + "</html>" );
	}
	
	/** index of a value in a list of choices, or the middle (default) one **/
	private static int indexOf(final int [] values, final int value)
	{
		for(int i = 0; i < values.length; i++)
			if(values[i] == value)
				return i;
		return 1;
	}
}
