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
package bvb.io;


import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

import org.janelia.saalfeldlab.n5.bdv.N5ViewerCreator;
import org.janelia.saalfeldlab.n5.bdv.N5ViewerTreeCellRenderer;
import org.janelia.saalfeldlab.n5.ij.N5Importer;
import org.janelia.saalfeldlab.n5.ui.DatasetSelectorDialog;

import bvb.core.BVBSettings;
import bvb.core.BigVolumeBrowser;
import bvb.gui.NumberField;
import ij.Prefs;
import ij.gui.GenericDialog;
import ij.io.OpenDialog;

public class N5OpenDialog extends N5ViewerCreator
{
	private DatasetSelectorDialog dialogBVB;
	
	public void openBVB(final BigVolumeBrowser bvb) 
	{
		openBVB(bvb, false);
	}
	
	/** live == true: the dataset is still being written (OME-NGFF only), see LiveN5ImgLoader **/
	public void openBVB(final BigVolumeBrowser bvb, final boolean live)
	{
		openBVB(bvb, live, "");
	}

	/** initialPath: container location (local path or URI) pre-filled in the dialog,
	 *  empty string for none **/
	public void openBVB(final BigVolumeBrowser bvb, final boolean live, final String initialPath)
	{
		final long [] liveSettings = new long [] {1000, 0};
		if(live)
		{
			final DecimalFormatSymbols symbols = new DecimalFormatSymbols();
			symbols.setDecimalSeparator('.');
			DecimalFormat df3 = new DecimalFormat ("#.#####", symbols);
			final JPanel pOMEZarrLiveSettings = new JPanel(new GridBagLayout());
			final NumberField nfLiveN5PollMs =  new NumberField(5);
			final NumberField nfLiveN5IdleS =  new NumberField(5);
			nfLiveN5PollMs.setLimits( 0.0, Double.MAX_VALUE );
			nfLiveN5IdleS.setLimits( 0.0, Double.MAX_VALUE );
			nfLiveN5PollMs.setText( df3.format( Prefs.get( "BVB.liveN5PollMs", 1000 )) );
			nfLiveN5IdleS.setText( df3.format( Prefs.get( "BVB.liveN5IdleS", 0 )) );
			GridBagConstraints gbc = new GridBagConstraints();
			gbc.insets = new Insets(4, 0, 4, 0);
			gbc.gridx = 0;
			gbc.gridy = 0;
			gbc.gridwidth = 3;
			gbc.anchor = GridBagConstraints.WEST;
			pOMEZarrLiveSettings.add( new JLabel("Disk blocks check parameters:"), gbc);
			gbc.gridwidth = 1;
			
			gbc.gridy++;
			gbc.gridx = 0;
			pOMEZarrLiveSettings.add( new JLabel("Check for new blocks every "), gbc);
			gbc.gridx++;
			pOMEZarrLiveSettings.add(nfLiveN5PollMs, gbc);
			gbc.gridx++;
			pOMEZarrLiveSettings.add(new JLabel(" ms"), gbc);
			
			gbc.gridy++;
			gbc.gridx = 0;
			pOMEZarrLiveSettings.add( new JLabel("Stop after no new blocks for "), gbc);
			gbc.gridx++;
			pOMEZarrLiveSettings.add(nfLiveN5IdleS, gbc);
			gbc.gridx++;
			pOMEZarrLiveSettings.add(new JLabel(" s (0 = never)"), gbc);
			
			int reply = JOptionPane.showConfirmDialog(null, pOMEZarrLiveSettings, "OME-Zarr live view", 
					JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
			if (reply == JOptionPane.OK_OPTION) 
			{
				liveSettings[0] = Math.max( 100, (long)Double.parseDouble( nfLiveN5PollMs.getText() ) );
				final long idleS = Math.max( 0, (long)Double.parseDouble( nfLiveN5IdleS.getText() ) );
				liveSettings[1] = idleS * 1000;
				Prefs.set( "BVB.liveN5PollMs", liveSettings[0] );
				Prefs.set( "BVB.liveN5IdleS", idleS );
			}
			else
				return;
			
//			final GenericDialog gd = new GenericDialog("Live OME-Zarr");
//			gd.addMessage( "Blocks that are not written yet appear once they are on disk." );
//			gd.addNumericField( "Check for new blocks every", Prefs.get( "BVB.liveN5PollMs", 1000 ), 0, 6, "ms" );
//			gd.addNumericField( "Stop after no new blocks for", Prefs.get( "BVB.liveN5IdleS", 0 ), 0, 6, "s (0 = never)" );
//			gd.showDialog();
//			if(gd.wasCanceled())
//				return;
//			liveSettings[0] = Math.max( 100, (long)gd.getNextNumber() );
//			final long idleS = Math.max( 0, (long)gd.getNextNumber() );
//			liveSettings[1] = idleS * 1000;
//			Prefs.set( "BVB.liveN5PollMs", liveSettings[0] );
//			Prefs.set( "BVB.liveN5IdleS", idleS );
		}

		final ThreadPoolExecutor exec = (ThreadPoolExecutor) Executors.newFixedThreadPool(ij.Prefs.getThreads());
		//the dialog has no close callback, let idle threads end instead of leaking them
		exec.setKeepAliveTime( 10, TimeUnit.SECONDS );
		exec.allowCoreThreadTimeOut( true );
		OpenDialog.setDefaultDirectory( BVBSettings.lastDir  );
		dialogBVB = new DatasetSelectorDialog(
				new N5Importer.N5ViewerReaderFun(),
				new N5Importer.N5BasePathFun(),
				initialPath == null ? "" : initialPath,
				n5vGroupParsers,
				n5vParsers);

		dialogBVB.setLoaderExecutor(exec);
		dialogBVB.setTreeRenderer(new N5ViewerTreeCellRenderer(false));
		dialogBVB.setContainerPathUpdateCallback(x -> {});
		try
		{
		dialogBVB.run(selection -> 
		{
			try 
			{
				final URI uri = selection.n5.getURI();
				if(uri.getScheme().equalsIgnoreCase( "file" ))
				{
					//if file system, let's update last folder
					final Path folderPath = Paths.get(uri).getParent();
				    BVBSettings.lastDir = folderPath.toAbsolutePath().toString();
				    Prefs.set( "BVB.lastDir", BVBSettings.lastDir );
				}
				if(live)
					N5ViewerBVB.addLiveN5ViewerSelectionToBVB( bvb, selection, liveSettings[0], liveSettings[1] );
				else
					N5ViewerBVB.addN5ViewerSelectionToBVB( bvb, selection );
			}
			catch ( final Exception e )
			{
				reportOpenError( selection.n5.getURI().toString(), live, e );
			}
		});
		}
		catch ( final Exception e )
		{
			reportOpenError( null, live, e );
		}
		//System.out.println( "done");
	}

	/**
	 * Shows why a dataset could not be opened (also printed to the console with its stack trace).
	 * Runs on the Swing thread, since this is called from the dataset dialog's loader threads.
	 */
	static void reportOpenError( final String location, final boolean live, final Throwable e )
	{
		e.printStackTrace();
		Throwable root = e;
		while ( root.getCause() != null && root.getCause() != root )
			root = root.getCause();
		final StringBuilder msg = new StringBuilder();
		msg.append( "Could not open " ).append( live ? "live " : "" ).append( "OME-Zarr / N5" );
		if ( location != null )
			msg.append( ":\n" ).append( location );
		msg.append( "\n\n" ).append( root.getClass().getSimpleName() );
		if ( root.getMessage() != null )
			msg.append( ": " ).append( root.getMessage() );
		if ( live )
			msg.append( "\n\nIn live mode the metadata (.zattrs / .zarray or zarr.json) must already be\n"
					+ "on disk when the dataset is opened; the chunks may follow later.\n"
					+ "Wait until the writer has created it and try again." );
		final String text = msg.toString();
		final String title = live ? "BVB: cannot open live OME-Zarr" : "BVB: cannot open OME-Zarr / N5";
		javax.swing.SwingUtilities.invokeLater( () -> JOptionPane.showMessageDialog( null, text, title, JOptionPane.ERROR_MESSAGE ) );
	}
}
