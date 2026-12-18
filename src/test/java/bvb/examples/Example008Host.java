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
package bvb.examples;

import java.awt.FlowLayout;
import java.util.Random;

import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;

import org.scijava.ui.behaviour.io.InputTriggerConfig;
import org.scijava.ui.behaviour.util.Actions;

import ij.ImageJ;
import net.imglib2.realtransform.AffineTransform3D;

import bvb.core.BVBCards;
import bvb.core.BVBHost;
import bvb.core.BigVolumeBrowser;

/**
 * How a program can embed BVB (as SNT will): a {@link BVBHost} adds its own card and key binding,
 * removes a card it does not need, follows timepoint and view changes, 
 * and blocks BVB restarts while "tracing" is on. 
 * Try F10 (BVV settings) with the "Tracing" box ticked and not ticked.
 */
public class Example008Host implements BVBHost
{
	/** state of the host, kept across BVB restarts (the UI is not) **/
	volatile boolean bTracing = false;
	
	JCheckBox cbTracing;
	
	long lastViewPrint = 0;
	
	@Override
	public void install(final BigVolumeBrowser bvb)
	{
		//own card
		final JPanel panel = new JPanel( new FlowLayout( FlowLayout.LEFT ) );
		cbTracing = new JCheckBox( "Tracing (blocks BVB restart)", bTracing );
		cbTracing.addItemListener( e -> bTracing = cbTracing.isSelected() );
		panel.add( cbTracing );
		panel.add( new JLabel( "ctrl T toggles" ) );
		bvb.addCard( "Tracing", panel, true );
		
		//a card the host does not need
		bvb.removeCard( BVBCards.CARD_ADD_VOLUMES );
		
		//own key binding
		final Actions actions = new Actions( new InputTriggerConfig() );
		actions.runnableAction( () -> cbTracing.setSelected( !cbTracing.isSelected() ), "host toggle tracing", "ctrl T" );
		actions.install( bvb.getKeybindings(), "host actions" );
		
		System.out.println( "Host UI installed" );
	}
	
	@Override
	public String getRestartBlockReason()
	{
		return bTracing ? "Tracing in progress (untick \"Tracing\" first)." : null;
	}
	
	@Override
	public void timePointChanged(final int timePoint)
	{
		System.out.println( "Host: timepoint " + timePoint );
	}
	
	@Override
	public void viewChanged(final AffineTransform3D viewerTransform)
	{
		//called on every frame while dragging, print at most twice a second
		final long now = System.currentTimeMillis();
		if(now - lastViewPrint > 500)
		{
			lastViewPrint = now;
			System.out.println( "Host: view changed" );
		}
	}
	
	@Override
	public void bvbRestarted()
	{
		System.out.println( "Host: BVB restarted" );
	}
	
	@Override
	public void bvbClosed()
	{
		System.out.println( "Host: BVB closed" );
	}
	
	public static void main(final String[] args)
	{
		new ImageJ();
		final BigVolumeBrowser bvb = new BigVolumeBrowser();
		final Example008Host host = new Example008Host();
		bvb.startBVB( "Host example", host );
		bvb.addSkeleton( "neuron", Example005Skeleton.randomNeuron( new Random( 1 ), 0, 0, 0, true ), true );
	}
}
